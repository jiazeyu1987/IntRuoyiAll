package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskMapper;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionBackfillDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderCompletionBackfillMapper;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionReplenishmentListItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionReplenishmentListMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationProcessDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventRevisionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderDetailReadMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrOperationAuditEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrOperationAuditEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStatus;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamMaintenanceAuditDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamMaintenanceAuditMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesTeamLeaderActiveOrderEventPartyReadDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesTeamLeaderActiveOrderDetailReadDO;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationProcessMapper;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineProcessMaterial;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineDefectReasonOption;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineProcessMaterialService;
import cn.iocoder.yudao.module.mes.service.pro.frontline.PqcResultValueValidator;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchRecordSignatureSubjectAdapter;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService;
import cn.iocoder.yudao.module.mes.service.qa.regulation.QaProcessDisplayName;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureQueryService;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureEvidenceDTO;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureVerificationDTO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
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
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PQC_QA_SOURCE_SNAPSHOT_INVALID;

@Service
@Validated
public class MesTeamLeaderActiveOrderDetailServiceImpl implements MesTeamLeaderActiveOrderDetailService {
    @jakarta.annotation.Resource private MesInternalProductionReview internalReview;
    private static final Logger LOGGER = LoggerFactory.getLogger(MesTeamLeaderActiveOrderDetailServiceImpl.class);

    @jakarta.annotation.Resource private cn.iocoder.yudao.module.system.api.permission.PermissionApi permissionApi;
    @jakarta.annotation.Resource private MesPackagingLeaderAccess packagingAccess;
    @jakarta.annotation.Resource private MesTeamLeaderActiveOrderReleaseLossSourceReader formalLossSourceReader;
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptMapper formalLossReceiptMapper;

    @jakarta.annotation.Resource private MesLocalTestRunSourceGuard localSources;
    @jakarta.annotation.Resource private MesFormalProductionPickListSourceResolver lossUnitPickSources;
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesMarketReleaseAccess marketReleaseAccess;

    @jakarta.annotation.Resource private cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService verifiedSignatureFacts;
    @jakarta.annotation.Resource private MesCorrectionSignatureEvidenceReader correctionSignatureEvidenceReader;
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolTimelineReadMapper timelineReadMapper;
    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrRecordChangeEventMapper recordChangeEventMapper;
    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper batchExecutionMapper;
    @jakarta.annotation.Resource
    private MesProEdhrWorkTaskMapper workTaskMapper;

    private static final Function<MesTeamLeaderActiveOrderDetailReadDO, BigDecimal> READ_ROW_REQUIRED_QUANTITY =
            MesTeamLeaderActiveOrderDetailReadDO::getRequiredQuantity;
    private static final Function<MesTeamLeaderActiveOrderDetail.ProcessDetail, BigDecimal> READ_DETAIL_REQUIRED_QUANTITY =
            MesTeamLeaderActiveOrderDetail.ProcessDetail::getRequiredQuantity;

    private final MesProcessPoolActiveOrderMapper activeOrderMapper;
    private final MesProcessPoolActiveOrderDetailReadMapper detailReadMapper;
    @jakarta.annotation.Resource private MesActiveOrderReplenishmentQueryService replacementSupplements;
    @jakarta.annotation.Resource private ReplacementLotRegistry lotRegistry;
    private final MesFrontlineProcessMaterialService processMaterialService;
    @jakarta.annotation.Resource private MesPqcConcessionProgressResolver concessionProgressResolver;
    private final MesPqcInspectionTaskMapper pqcTaskMapper;
    private final MesPqcProcessInspectionAggregateDetailMapper pqcAggregateDetailMapper;
    private final MesQaInspectionRegulationProcessMapper qaProcessMapper;
    private final ErpKingdeeProductionReplenishmentListItemMapper replenishmentListItemMapper;
    private final ErpKingdeeProductionReplenishmentListMapper replenishmentListMapper;
    private final ErpKingdeeProductionPickListMapper pickListMapper;
    private final ErpKingdeeProductionPickListItemMapper pickListItemMapper;
    private final MesMdItemMapper itemMapper;
    private final MesProcessPoolActiveOrderCompletionBackfillMapper backfillMapper;
    private final MesProProcessPoolEventMapper eventMapper;
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper businessReviewMapper;
    private final MesProProcessPoolEventRevisionMapper eventRevisionMapper;
    private final MesProcessPoolActiveOrderReleaseApplicationMapper releaseApplicationMapper;
    private final MesProEdhrNonconformanceReviewMapper nonconformanceReviewMapper;
    private final MesProEdhrOperationAuditEventMapper operationAuditEventMapper;
    private final MesProEdhrReleaseTransactionMapper releaseTransactionMapper;
    private final MesProcessPoolTeamMaintenanceAuditMapper maintenanceAuditMapper;
    private final ElectronicSignatureQueryService signatureQueryService;
    private final MesSubmissionSignatureIdentityReader submissionSignatureIdentityReader;
    private final AdminUserService adminUserService;

    public MesTeamLeaderActiveOrderDetailServiceImpl(MesProcessPoolActiveOrderMapper activeOrderMapper,
                                                       MesProcessPoolActiveOrderDetailReadMapper detailReadMapper,
                                                       MesFrontlineProcessMaterialService processMaterialService,
                                                       MesPqcInspectionTaskMapper pqcTaskMapper,
                                                       MesPqcProcessInspectionAggregateDetailMapper pqcAggregateDetailMapper,
                                                       MesQaInspectionRegulationProcessMapper qaProcessMapper,
                                                       ErpKingdeeProductionReplenishmentListItemMapper replenishmentListItemMapper,
                                                       ErpKingdeeProductionReplenishmentListMapper replenishmentListMapper,
                                                       ErpKingdeeProductionPickListMapper pickListMapper,
                                                       ErpKingdeeProductionPickListItemMapper pickListItemMapper,
                                                       MesMdItemMapper itemMapper,
                                                       MesProcessPoolActiveOrderCompletionBackfillMapper backfillMapper,
                                                       MesProProcessPoolEventMapper eventMapper,
                                                       MesProProcessPoolEventRevisionMapper eventRevisionMapper,
                                                       MesProcessPoolActiveOrderReleaseApplicationMapper releaseApplicationMapper,
                                                       MesProEdhrNonconformanceReviewMapper nonconformanceReviewMapper,
                                                       MesProEdhrOperationAuditEventMapper operationAuditEventMapper,
                                                       MesProEdhrReleaseTransactionMapper releaseTransactionMapper,
                                                       MesProcessPoolTeamMaintenanceAuditMapper maintenanceAuditMapper,
                                                       ElectronicSignatureQueryService signatureQueryService,
                                                       MesSubmissionSignatureIdentityReader submissionSignatureIdentityReader,
                                                       AdminUserService adminUserService) {
        this.activeOrderMapper = activeOrderMapper;
        this.detailReadMapper = detailReadMapper;
        this.processMaterialService = processMaterialService;
        this.pqcTaskMapper = pqcTaskMapper;
        this.pqcAggregateDetailMapper = pqcAggregateDetailMapper;
        this.qaProcessMapper = qaProcessMapper;
        this.replenishmentListItemMapper = replenishmentListItemMapper;
        this.replenishmentListMapper = replenishmentListMapper;
        this.pickListMapper = pickListMapper;
        this.pickListItemMapper = pickListItemMapper;
        this.itemMapper = itemMapper;
        this.backfillMapper = backfillMapper;
        this.eventMapper = eventMapper;
        this.eventRevisionMapper = eventRevisionMapper;
        this.releaseApplicationMapper = releaseApplicationMapper;
        this.nonconformanceReviewMapper = nonconformanceReviewMapper;
        this.operationAuditEventMapper = operationAuditEventMapper;
        this.releaseTransactionMapper = releaseTransactionMapper;
        this.maintenanceAuditMapper = maintenanceAuditMapper;
        this.signatureQueryService = signatureQueryService;
        this.submissionSignatureIdentityReader = submissionSignatureIdentityReader;
        this.adminUserService = adminUserService;
    }

    @Override
    public MesTeamLeaderActiveOrderDetail getDetail(Long leaderUserId, Long activeOrderId) {
        MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectById(activeOrderId);
        boolean readable = activeOrder != null
                && (Objects.equals(activeOrder.getLeaderUserId(), leaderUserId) || packagingAccess.canAccess(leaderUserId, activeOrder)
                    || cn.iocoder.yudao.module.mes.service.pro.inprocess.MesInProcessOrderReadScope.canRead(permissionApi, leaderUserId, activeOrder));
        boolean active = activeOrder != null
                && MesTeamLeaderActiveOrderServiceImpl.STATUS_ACTIVE.equals(activeOrder.getActiveStatus());
        LOGGER.info("Active order detail read requested: activeOrderId={}, leaderUserId={}, tenantId={}, "
                        + "orderExists={}, readable={}, activeStatus={}",
                activeOrderId, leaderUserId, activeOrder == null ? null : activeOrder.getTenantId(),
                activeOrder != null, readable, activeOrder == null ? null : activeOrder.getActiveStatus());
        if (!readable || !active) {
            LOGGER.warn("Active order detail read rejected: activeOrderId={}, leaderUserId={}, tenantId={}, "
                            + "orderExists={}, readable={}, activeStatus={}",
                    activeOrderId, leaderUserId, activeOrder == null ? null : activeOrder.getTenantId(),
                    activeOrder != null, readable, activeOrder == null ? null : activeOrder.getActiveStatus());
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS, activeOrderId);
        }
        try {
            MesTeamLeaderActiveOrderDetail detail = buildDetail(activeOrder, activeOrderId, false,
                    PqcSignaturePurpose.READ_PROJECTION);
            LOGGER.info("Active order detail read succeeded: activeOrderId={}, tenantId={}, processCount={}, "
                            + "pqcSubmissionCount={}, operationFactCount={}",
                    activeOrderId, activeOrder.getTenantId(), detail.getProcesses() == null ? null : detail.getProcesses().size(),
                    detail.getPqcSubmissions() == null ? null : detail.getPqcSubmissions().size(),
                    detail.getOperationFacts() == null ? null : detail.getOperationFacts().size());
            return detail;
        } catch (RuntimeException ex) {
            LOGGER.error("Active order detail read failed: activeOrderId={}, tenantId={}, workOrderId={}, "
                            + "routeId={}, routeVersionId={}, activeStatus={}, businessStatus={}, "
                            + "exceptionType={}, exceptionMessage={}",
                    activeOrderId, activeOrder.getTenantId(), activeOrder.getWorkOrderId(), activeOrder.getRouteId(),
                    activeOrder.getRouteVersionId(), activeOrder.getActiveStatus(), activeOrder.getBusinessStatus(),
                    ex.getClass().getName(), ex.getMessage(), ex);
            throw ex;
        }
    }

    @Override
    public MesTeamLeaderActiveOrderDetail.PqcOrderContext getPqcOrderContext(Long activeOrderId, Long workOrderId) {
        marketReleaseAccess.requireActiveOrderReadable(activeOrderId);
        var rows = detailReadMapper.selectByActiveOrderId(activeOrderId);
        if (rows == null || rows.isEmpty()) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        Map<ProcessIdentity, ProcessAccumulator> processes = new LinkedHashMap<>();
        for (var row : rows) {
            validateProcessRow(row, activeOrderId);
            if (!activeOrderId.equals(row.getActiveOrderId()) || !workOrderId.equals(row.getWorkOrderId())) {
                throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS, activeOrderId);
            }
            var key = new ProcessIdentity(row.getRouteProcessId(), row.getProcessId());
            var process = processes.computeIfAbsent(key, ignored -> new ProcessAccumulator(row));
            if (row.getEventId() != null) {
                process.addProductionRecord(row, activeOrderId);
            }
        }
        var submissionsByEventId = processes.values().stream().flatMap(process -> process.submissions.stream())
                .collect(Collectors.groupingBy(MesTeamLeaderActiveOrderDetail.SubmissionDetail::getEventId));
        if (!submissionsByEventId.isEmpty()) {
            for (var row : timelineReadMapper.selectSignaturesByEventIds(List.copyOf(submissionsByEventId.keySet()))) {
                var submissions = submissionsByEventId.get(row.getEventId());
                if (submissions == null) continue;
                var signature = new MesTeamLeaderActiveOrderDetail.SignatureDetail()
                        .setSignatureId(row.getSignatureId()).setSignerName(row.getSignerName())
                        .setSignedAt(row.getSignedAt()).setBusinessOccurredAt(row.getCompletedAt())
                        .setRole(row.getSignatureType());
                if ("SUBMISSION".equals(row.getSignatureType())) submissions.forEach(submission -> submission.setSubmitterSignature(signature));
                if ("REVIEW".equals(row.getSignatureType())) submissions.forEach(submission -> submission.setReviewerSignature(signature));
            }
        }
        var first = rows.get(0);
        return new MesTeamLeaderActiveOrderDetail.PqcOrderContext(first.getWorkOrderQuantity(), first.getBatchCode(),
                first.getProductSpecification(), processes.values().stream().map(ProcessAccumulator::toDetail).toList());
    }

    @Override
    public MesTeamLeaderActiveOrderDetail getFormalDetail(Long activeOrderId) {
        MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectById(activeOrderId);
        if (activeOrder == null) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS, activeOrderId);
        }
        return buildDetail(activeOrder, activeOrderId, false, PqcSignaturePurpose.FORMAL_CONSUMPTION);
    }

    @Override
    public MesTeamLeaderActiveOrderDetail getArchivedFormalDetail(Long activeOrderId) {
        MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectByIdIgnoreDeleted(activeOrderId);
        if (activeOrder == null) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS, activeOrderId);
        }
        return buildDetail(activeOrder, activeOrderId, true, PqcSignaturePurpose.READ_PROJECTION);
    }

    @Override
    public MesTeamLeaderActiveOrderDetail getArchivedSignatureDetail(Long activeOrderId, Long signatureId) {
        if (signatureId == null || signatureId <= 0) {
            throw new IllegalArgumentException("SIGNATURE_DETAIL_ID_REQUIRED");
        }
        MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectByIdIgnoreDeleted(activeOrderId);
        if (activeOrder == null) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS, activeOrderId);
        }
        return buildDetail(activeOrder, activeOrderId, true, PqcSignaturePurpose.READ_PROJECTION, signatureId);
    }

    private MesTeamLeaderActiveOrderDetail buildDetail(MesProcessPoolActiveOrderDO activeOrder, Long activeOrderId,
                                                        boolean archivedFormalSource, PqcSignaturePurpose signaturePurpose) {
        var detail = buildDetail(activeOrder, activeOrderId, archivedFormalSource, signaturePurpose, null);
        if (signaturePurpose != PqcSignaturePurpose.READ_PROJECTION || detail.getReworkSource() == null) return detail;
        // 每一跳均从已签署返工处置中取原周期，不按工单号合并，不改动完工凭证及当前周期产量。
        var seen = new java.util.HashSet<Long>();
        seen.add(activeOrderId);
        var previous = new ArrayList<MesTeamLeaderActiveOrderDetail.PreviousLossCycle>();
        var source = detail.getReworkSource();
        while (source != null) {
            Long sourceId = source.getSourceActiveOrderId();
            if (!seen.add(sourceId)) throw new IllegalStateException("返工周期关联重复");
            var original = activeOrderMapper.selectByIdIgnoreDeleted(sourceId);
            if (original == null || !Objects.equals(original.getTenantId(), activeOrder.getTenantId())
                    || !Objects.equals(original.getWorkOrderId(), activeOrder.getWorkOrderId())
                    || !Objects.equals(original.getId(), sourceId) || !"REWORKED".equals(original.getBusinessStatus())) {
                throw new IllegalStateException("原生产周期信息不一致，无法核对损耗");
            }
            var archived = buildDetail(original, sourceId, true, PqcSignaturePurpose.READ_PROJECTION, null);
            previous.add(new MesTeamLeaderActiveOrderDetail.PreviousLossCycle(
                    sourceId, archived.getProcesses(), archived.getFormalLossSummary()));
            source = archived.getReworkSource();
        }
        return detail.setPreviousLossCycles(List.copyOf(previous));
    }

    private MesTeamLeaderActiveOrderDetail buildDetail(MesProcessPoolActiveOrderDO activeOrder, Long activeOrderId,
                                                        boolean archivedFormalSource, PqcSignaturePurpose signaturePurpose,
                                                        Long signatureId) {
        marketReleaseAccess.requireActiveOrderReadable(activeOrderId);
        List<MesTeamLeaderActiveOrderDetailReadDO> rows = archivedFormalSource && "REWORKED".equals(activeOrder.getBusinessStatus())
                ? detailReadMapper.selectArchivedReworkByActiveOrderId(activeOrderId, activeOrder.getTenantId())
                : detailReadMapper.selectByActiveOrderId(activeOrderId);
        LOGGER.info("Active order detail projection rows loaded: activeOrderId={}, tenantId={}, "
                        + "archivedFormalSource={}, rowCount={}",
                activeOrderId, activeOrder.getTenantId(), archivedFormalSource, rows == null ? null : rows.size());
        if (rows == null || rows.isEmpty()) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        MesTeamLeaderActiveOrderDetailReadDO first = rows.get(0);
        requireText(first.getWorkOrderCode(), activeOrderId);
        requireText(first.getRouteName(), activeOrderId);

        // A correction is admitted only through the same order's persisted production/PQC event below.
        MesProProcessPoolEventRevisionDO signatureRevision = signatureId == null ? null
                : eventRevisionMapper.selectBySignatureId(signatureId);
        Long revisionEventId = signatureRevision != null
                && MesProProcessPoolEventRevisionDO.STATUS_EFFECTIVE.equals(signatureRevision.getRevisionStatus())
                ? signatureRevision.getEventId() : null;

        Map<ProcessIdentity, ProcessAccumulator> accumulators = new LinkedHashMap<>();
        for (MesTeamLeaderActiveOrderDetailReadDO row : rows) {
            validateProcessRow(row, activeOrderId);
            ProcessIdentity identity = new ProcessIdentity(row.getRouteProcessId(), row.getProcessId());
            ProcessAccumulator accumulator = accumulators.computeIfAbsent(identity,
                    ignored -> new ProcessAccumulator(row));
            if (signatureId == null || Objects.equals(signatureId, row.getSubmitterSignatureId())
                    || (!Boolean.TRUE.equals(row.getReviewerSimulated())
                        && Objects.equals(signatureId, row.getReviewerSignatureId()))
                    || (revisionEventId != null && Objects.equals(revisionEventId, row.getEventId()))) {
                accumulator.addSubmission(row, activeOrderId);
            }
        }
        FormalInputSourceSnapshot inputSourceSnapshot = resolveInputSourceSnapshot(activeOrder, activeOrderId);
        var usagesByCode = resolveInputMaterialUsages(inputSourceSnapshot);
        var inspectedPicks = attachInputMaterials(activeOrder, activeOrderId, accumulators, inputSourceSnapshot,
                archivedFormalSource, signatureId == null && revisionEventId == null && !archivedFormalSource
                        && "ACTIVE".equals(activeOrder.getActiveStatus()) && "ACTIVE".equals(activeOrder.getBusinessStatus()));
        Map<Long, List<MesPqcResubmissionEvidence.Resubmission>> pqcResubmissions = new LinkedHashMap<>();
        var pqcSubmissions = readPqcSubmissions(activeOrder, activeOrderId, signatureId, revisionEventId, pqcResubmissions);
        MesProcessPoolActiveOrderReleaseApplicationDO application =
                releaseApplicationMapper.selectLatestByActiveOrderId(activeOrderId);
        MesTeamLeaderActiveOrderDetail detail = new MesTeamLeaderActiveOrderDetail()
                .setActiveOrderId(activeOrderId)
                .setVersion(activeOrder.getVersion())
                .setWorkOrderId(first.getWorkOrderId())
                .setWorkOrderCode(first.getWorkOrderCode())
                .setBatchCode(first.getBatchCode())
                .setWorkOrderQuantity(first.getWorkOrderQuantity())
                .setDemandBillNo(first.getDemandBillNo())
                .setDrawingNumber(first.getDrawingNumber())
                .setProductCode(first.getProductCode())
                .setProductName(first.getProductName())
                .setProductSpecification(first.getProductSpecification())
                .setErpCreateTime(first.getErpCreateTime())
                .setRouteName(first.getRouteName())
                .setCompletionPickSnapshotPresent(inputSourceSnapshot != null)
                .setInputMaterialUsages(usagesByCode.values().stream().map(InputMaterialUsageAccumulator::toDetail).toList())
                .setProcesses(accumulators.values().stream().map(ProcessAccumulator::toDetail).toList())
                .setPqcSubmissions(pqcSubmissions)
                .setActiveOrderStatus(resolveActiveOrderStatus(application))
                .setOperationFacts(resolveOperationFacts(activeOrderId))
                .setReworkSource(resolveReworkSource(activeOrder));
        if (signatureId == null && signaturePurpose == PqcSignaturePurpose.READ_PROJECTION) {
            attachInternalSubmissions(activeOrder, accumulators);
        }
        if (signatureId == null) attachFormalLossSummary(detail, activeOrder, rows);
        detail.setMaterialLossUnitSource(resolveMaterialLossUnitSource(activeOrder, detail, archivedFormalSource, inspectedPicks));
        attachPickListMetadata(detail, OrderPickSelection.read(activeOrder.getPickSelectionJson()),
                usagesByCode, inputSourceSnapshot != null);
        attachPqcProductionRelease(detail, application, signaturePurpose);
        List<MesTeamLeaderActiveOrderDetail.OperationFact> operationFacts = new ArrayList<>(detail.getOperationFacts());
        if (signatureId == null) {
            var rejectedTrace = MesRejectedProductionOperationFacts.read(activeOrder, rows, detailReadMapper,
                    businessReviewMapper, eventRevisionMapper, correctionSignatureEvidenceReader,
                    review -> MesRejectedReviewActorNames.signedName(review, activeOrder.getTenantId(),
                            verifiedSignatureFacts::requireVerifiedFact));
            operationFacts.addAll(MesActiveOrderExecutionOperationFacts.project(detail, rejectedTrace));
            pqcResubmissions.values().forEach(rowsOfEvent -> rowsOfEvent.forEach(row -> operationFacts.add(row.operation())));
        }
        MesRejectedReviewActorNames.attach(operationFacts, activeOrder.getTenantId(),
                businessReviewMapper::selectById, verifiedSignatureFacts::requireVerifiedFact);
        operationAuditEventMapper.selectListByObject("WORK_ORDER_PREPARATION", String.valueOf(activeOrder.getWorkOrderId()))
                .forEach(event -> operationFacts.add(toActionOperationFact(event)));
        detail.setOperationFacts(operationFacts.stream().sorted(Comparator.comparing(
                MesTeamLeaderActiveOrderDetail.OperationFact::getOccurredAt, Comparator.reverseOrder())).toList());
        return detail;
    }


    private void attachFormalLossSummary(MesTeamLeaderActiveOrderDetail detail, MesProcessPoolActiveOrderDO order,
            List<MesTeamLeaderActiveOrderDetailReadDO> rows) {
        var receipt = formalLossReceiptMapper.selectByActiveOrderId(order.getId());
        if (receipt != null && cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptDO
                .RECEIPT_STATUS_BACKFILL_SUCCEEDED.equals(receipt.getReceiptStatus())) {
            if (!Objects.equals(order.getTenantId(), receipt.getTenantId())
                    || !Objects.equals(order.getId(), receipt.getActiveOrderId())
                    || !Objects.equals(order.getWorkOrderId(), receipt.getWorkOrderId())
                    || !Objects.equals(order.getRouteId(), receipt.getRouteId())
                    || !Objects.equals(order.getRouteVersionId(), receipt.getRouteVersionId()))
                throw new IllegalStateException("FORMAL_LOSS_RECEIPT_SCOPE_MISMATCH");
            detail.setFormalLossSummary(MesFormalProductionLossSummary.fromReceipt(receipt));
            return;
        }
        Map<Long, cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO> snapshots = new LinkedHashMap<>();
        for (var row : rows) snapshots.computeIfAbsent(row.getSnapshotId(), id -> {
            var snapshot = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO()
                    .setId(id).setActiveOrderId(order.getId()).setWorkOrderId(order.getWorkOrderId())
                    .setRouteId(order.getRouteId()).setRouteVersionId(order.getRouteVersionId())
                    .setRouteProcessId(row.getRouteProcessId()).setProcessId(row.getProcessId());
            snapshot.setTenantId(order.getTenantId());
            return snapshot;
        });
        detail.setFormalLossSummary(MesFormalProductionLossSummary.fromRead(formalLossSourceReader.readOnly(
                new MesTeamLeaderActiveOrderReleaseLossReportPlanCommand().setTenantId(order.getTenantId())
                        .setActiveOrderId(order.getId()).setWorkOrderId(order.getWorkOrderId())
                        .setRouteId(order.getRouteId()).setRouteVersionId(order.getRouteVersionId())
                        .setProcessSnapshots(List.copyOf(snapshots.values())))));
    }

    private MesTeamLeaderActiveOrderDetail.ReworkSourceDetail resolveReworkSource(MesProcessPoolActiveOrderDO current) {
        Long sourceId = current.getReworkSourceActiveOrderId(), reviewId = current.getReworkReviewId();
        if (sourceId == null && reviewId == null) {
            return null;
        }
        if (sourceId == null || sourceId <= 0 || reviewId == null || reviewId <= 0
                || current.getId() == null || Objects.equals(current.getId(), sourceId)
                || current.getTenantId() == null || current.getWorkOrderId() == null) {
            throw new IllegalStateException("REWORK_DETAIL_FORMAL_LINK_REQUIRED");
        }
        var source = activeOrderMapper.selectByIdIgnoreDeleted(sourceId);
        var review = nonconformanceReviewMapper.selectById(reviewId);
        if (source == null || review == null || !Objects.equals(source.getId(), sourceId)
                || !Objects.equals(review.getId(), reviewId)
                || !Objects.equals(current.getTenantId(), source.getTenantId())
                || !Objects.equals(current.getTenantId(), review.getTenantId())
                || !Objects.equals(current.getWorkOrderId(), source.getWorkOrderId())
                || !Objects.equals(current.getWorkOrderId(), review.getWorkOrderId())
                || !Objects.equals(sourceId, review.getActiveOrderId())
                || !"REMOVED".equals(source.getActiveStatus()) || !"REWORKED".equals(source.getBusinessStatus())
                || !"closed".equals(review.getReviewStatus()) || !"rework".equals(review.getDisposition())
                || review.getQaUserId() == null || review.getClosedAt() == null
                || review.getReviewCode() == null || review.getReviewCode().isBlank()
                || review.getReviewOpinion() == null || review.getReviewOpinion().isBlank()
                || review.getNonconformanceReason() == null || review.getNonconformanceReason().isBlank()) {
            throw new IllegalStateException("REWORK_DETAIL_SOURCE_REVIEW_MISMATCH");
        }
        if (review.getTraceSnapshotJson() == null || review.getTraceSnapshotJson().isBlank()) {
            throw new IllegalStateException("REWORK_DETAIL_QA_SNAPSHOT_REQUIRED");
        }
        JSONObject trace = JSON.parseObject(review.getTraceSnapshotJson());
        JSONObject signed = trace == null ? null : trace.getJSONObject("qaSignatureSnapshotJson");
        String aggregateHash = cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrQaDispositionAggregateHash.build(
                review, review.getDisposition(), review.getReviewMaterialUrl(), review.getReviewMaterialFileId(),
                review.getReviewMaterialsJson(), review.getReviewOpinion(), review.getQaUserId());
        if (signed == null || !Objects.equals(trace.getLong("reviewId"), reviewId)
                || !Objects.equals(trace.getString("sourceType"), review.getSourceType())
                || !Objects.equals(trace.getLong("sourceId"), review.getSourceId())
                || !Objects.equals(trace.getString("disposition"), "rework")
                || !Objects.equals(trace.getLong("qaUserId"), review.getQaUserId())
                || !Objects.equals(signed.getLong("reviewId"), reviewId)
                || !Objects.equals(signed.getLong("qaUserId"), review.getQaUserId())
                || !Objects.equals(signed.getString("actionType"), MesProBatchRecordExecutionSignatureService.ACTION_QA_DISPOSITION)
                || !Objects.equals(signed.getString("disposition"), "rework")
                || !Objects.equals(signed.getString("aggregateHash"), aggregateHash)) {
            throw new IllegalStateException("REWORK_DETAIL_QA_SNAPSHOT_MISMATCH");
        }
        Long signatureId = signed.getLong("signatureId");
        if (signatureId == null || signatureId <= 0) {
            throw new IllegalStateException("REWORK_DETAIL_QA_SIGNATURE_REQUIRED");
        }
        String action = MesProBatchRecordExecutionSignatureService.ACTION_QA_DISPOSITION;
        String subject = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(0L, action,
                null, null, null, null, null, null, null, "EDHR_NONCONFORMANCE_REVIEW", reviewId,
                "eDHR不合格评审处置", action, null, null, aggregateHash, null);
        ElectronicSignatureEvidenceDTO signature = signatureQueryService.getById(signatureId);
        if (signature == null || !Objects.equals(signature.id(), signatureId)
                || !Objects.equals(signature.actorId(), review.getQaUserId())
                || !Objects.equals(signature.moduleCode(), "MES") || !Objects.equals(signature.actionCode(), action)
                || !Objects.equals(signature.subjectType(), "MES_BATCH_RECORD")
                || !Objects.equals(signature.subjectId(), subject)
                || !Objects.equals(signature.subjectVersion(), cn.hutool.crypto.digest.DigestUtil.sha256Hex(subject))
                || !Objects.equals(signature.reason(), review.getReviewOpinion())
                || !"VALID".equals(signature.verificationStatus()) || signature.signedAt() == null
                || signature.contentHash() == null || signature.contentHash().isBlank()
                || signature.evidenceHash() == null || signature.evidenceHash().isBlank()) {
            throw new IllegalStateException("REWORK_DETAIL_QA_SIGNATURE_MISMATCH");
        }
        ElectronicSignatureVerificationDTO verification = signatureQueryService.verifyEvidence(signatureId);
        if (verification == null || !Objects.equals(verification.signatureId(), signatureId)
                || !"VALID".equals(verification.verificationStatus())
                || !Objects.equals(signature.contentHash(), verification.storedContentHash())
                || !Objects.equals(signature.contentHash(), verification.calculatedContentHash())
                || !Objects.equals(signature.evidenceHash(), verification.storedEvidenceHash())
                || !Objects.equals(signature.evidenceHash(), verification.calculatedEvidenceHash())) {
            throw new IllegalStateException("REWORK_DETAIL_QA_EVIDENCE_MISMATCH");
        }
        var expectedCanonical = new MesBatchRecordSignatureSubjectAdapter().loadAndAuthorize(
                new cn.iocoder.yudao.module.signature.api.dto.SignatureSubjectCommand(review.getQaUserId(), "MES", action,
                        "MES_BATCH_RECORD", subject, signature.subjectVersion(), review.getReviewOpinion()));
        JSONObject actualCanonical = JSON.parseObject(signature.canonicalContentJson());
        if (actualCanonical == null) {
            throw new IllegalStateException("REWORK_DETAIL_QA_CANONICAL_MISMATCH");
        }
        if (actualCanonical.containsKey("signatureIdentity")) {
            JSONObject identity = actualCanonical.getJSONObject("signatureIdentity");
            if (identity == null || signature.actorDisplayName() == null || signature.actorDisplayName().isBlank()
                    || !identity.keySet().equals(Set.of("domain", "signerId", "displayName", "operatorId", "tenantId"))
                    || !"SYSTEM_USER".equals(identity.getString("domain"))
                    || !Objects.equals(identity.getLong("tenantId"), current.getTenantId())
                    || !Objects.equals(identity.getLong("signerId"), review.getQaUserId())
                    || !Objects.equals(identity.getLong("operatorId"), review.getQaUserId())
                    || !Objects.equals(identity.getString("displayName"), signature.actorDisplayName())) {
                throw new IllegalStateException("REWORK_DETAIL_QA_IDENTITY_MISMATCH");
            }
        }
        if (!JsonUtils.parseTree(expectedCanonical.canonicalContentJson()).equals(signature.businessContent())) {
            throw new IllegalStateException("REWORK_DETAIL_QA_CANONICAL_MISMATCH");
        }
        return new MesTeamLeaderActiveOrderDetail.ReworkSourceDetail()
                .setCurrentActiveOrderId(current.getId()).setSourceActiveOrderId(sourceId)
                .setSourceBusinessStatus(source.getBusinessStatus()).setReviewId(reviewId).setReviewCode(review.getReviewCode())
                .setNonconformanceReason(review.getNonconformanceReason()).setReviewOpinion(review.getReviewOpinion())
                .setQaUserId(review.getQaUserId()).setDisposedAt(review.getClosedAt())
                .setQaSignature(new MesTeamLeaderActiveOrderDetail.SignatureDetail()
                        .setSignatureId(signatureId).setSignerName(signature.actorDisplayName())
                        .setSignedAt(signature.signedAt()).setBusinessOccurredAt(signature.businessOccurredAt()).setRole(action))
                .setQaSignatureEvidence(signature).setQaSignatureVerification(verification);
    }

    private MesTeamLeaderActiveOrderDetail.ActiveOrderStatusSummary resolveActiveOrderStatus(
            MesProcessPoolActiveOrderReleaseApplicationDO application) {
        if (application == null) {
            return new MesTeamLeaderActiveOrderDetail.ActiveOrderStatusSummary()
                    .setStatus("NOT_APPLIED")
                    .setStatusLabel("未申请");
        }
        String status = application.getApplicationStatus();
        if ("NONCONFORMANCE_VOID".equals(status) || "NONCONFORMANCE_REWORK".equals(status)) {
            var review = application.getQaClosureReviewId() == null ? null
                    : nonconformanceReviewMapper.selectById(application.getQaClosureReviewId());
            String disposition = "NONCONFORMANCE_VOID".equals(status) ? "void" : "rework";
            if (review == null || !Objects.equals(review.getTenantId(), application.getTenantId())
                    || !Objects.equals(application.getActiveOrderId(), review.getActiveOrderId())
                    || !Objects.equals(application.getWorkOrderId(), review.getWorkOrderId())
                    || !"closed".equals(review.getReviewStatus()) || !disposition.equals(review.getDisposition())
                    || review.getClosedAt() == null || review.getFrozenAt() == null || application.getAppliedAt() == null
                    || application.getAppliedAt().isAfter(review.getFrozenAt())
                    || review.getClosedAt().isBefore(review.getFrozenAt())
                    || (review.getBatchExecutionId() != null && !Objects.equals(review.getBatchExecutionId(), application.getBatchExecutionId()))
                    || !matchesQaClosureSource(review, application)) {
                throw new IllegalStateException("ACTIVE_ORDER_QA_CLOSURE_EVIDENCE_INVALID");
            }
            return new MesTeamLeaderActiveOrderDetail.ActiveOrderStatusSummary().setStatus(status)
                    .setStatusLabel("void".equals(disposition) ? "已作废" : "已返工关闭");
        }
        if ("BATCH_VOIDED".equals(status)) {
            var id = JsonUtils.parseTree(application.getDossierSummaryJson()).path("batchVoid").path("changeEventId");
            var change = id.isIntegralNumber() && id.canConvertToLong() && id.longValue() > 0
                    ? recordChangeEventMapper.selectOne(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrRecordChangeEventDO>()
                            .eq("id", id.longValue()).eq("tenant_id", application.getTenantId())) : null;
            if (change == null || application.getBatchExecutionId() == null
                    || !Objects.equals(application.getBatchExecutionId(), change.getBatchExecutionId())
                    || !"VOID".equals(change.getChangeType()) || !"BATCH".equals(change.getTargetScope())
                    || !"EFFECTIVE".equals(change.getChangeStatus()) || change.getEffectiveAt() == null) {
                throw new IllegalStateException("ACTIVE_ORDER_BATCH_VOID_EVIDENCE_INVALID");
            }
            return new MesTeamLeaderActiveOrderDetail.ActiveOrderStatusSummary().setStatus(status).setStatusLabel("已作废");
        }
        if (MesReleaseFlowStatus.PQC_RELEASE_REJECTED.equals(status)) {
            MesProEdhrNonconformanceReviewDO review =
                    nonconformanceReviewMapper.selectLatestBySource("PQC_RELEASE", application.getId());
            if (review != null && "closed".equals(review.getReviewStatus())
                    && "void".equals(review.getDisposition())) {
                return new MesTeamLeaderActiveOrderDetail.ActiveOrderStatusSummary()
                        .setStatus("VOIDED")
                        .setStatusLabel("已作废");
            }
        }
        String label = switch (status) {
            case MesReleaseFlowStatus.PQC_RELEASE_PENDING -> "待PQC放行";
            case MesReleaseFlowStatus.PQC_RELEASE_REJECTED -> "待审查";
            case MesReleaseFlowStatus.REPORT_UPLOAD_PENDING, MesReleaseFlowStatus.MANAGER_RELEASE_PENDING ->
                    "待上市放行";
            case MesReleaseFlowStatus.RELEASED -> "已上市放行";
            default -> throw new IllegalStateException("ACTIVE_ORDER_RELEASE_STATUS_INVALID: " + status);
        };
        return new MesTeamLeaderActiveOrderDetail.ActiveOrderStatusSummary()
                .setStatus(status)
                .setStatusLabel(label);
    }

    private boolean matchesQaClosureSource(MesProEdhrNonconformanceReviewDO review,
            MesProcessPoolActiveOrderReleaseApplicationDO application) {
        if (review.getSourceId() == null || review.getSourceId() <= 0 || review.getSourceType() == null) return false;
        return switch (review.getSourceType()) {
            case "PQC_RELEASE" -> Objects.equals(application.getId(), review.getSourceId());
            case "ACTIVE_ORDER" -> Objects.equals(application.getActiveOrderId(), review.getSourceId());
            case "PQC_SUBMISSION" -> {
                var event = eventMapper.selectById(review.getSourceId());
                var task = pqcTaskMapper.selectBySubmittedEventId(review.getSourceId());
                yield event != null && task != null && "PQC_INSPECTION".equals(event.getEventType())
                        && Objects.equals(application.getTenantId(), event.getTenantId())
                        && Objects.equals(application.getTenantId(), task.getTenantId())
                        && Objects.equals(application.getWorkOrderId(), event.getWorkOrderId())
                        && Objects.equals(application.getWorkOrderId(), task.getWorkOrderId())
                        && Objects.equals(application.getActiveOrderId(), task.getActiveOrderId());
            }
            case "DEVIATION" -> {
                var batch = batchExecutionMapper.selectById(review.getSourceId());
                yield batch != null && Objects.equals(review.getSourceId(), review.getBatchExecutionId())
                        && Objects.equals(application.getBatchExecutionId(), batch.getId())
                        && Objects.equals(application.getWorkOrderId(), batch.getWorkOrderId())
                        && Objects.equals(application.getTenantId(), batch.getTenantId());
            }
            default -> false;
        };
    }

    private List<MesTeamLeaderActiveOrderDetail.OperationFact> resolveOperationFacts(Long activeOrderId) {
        List<MesProEdhrOperationAuditEventDO> events =
                operationAuditEventMapper.selectSuccessfulListByActiveOrderId(activeOrderId);
        List<MesProcessPoolTeamMaintenanceAuditDO> maintenanceAudits =
                maintenanceAuditMapper.selectSuccessfulListByActiveOrderId(activeOrderId);
        List<MesTeamLeaderActiveOrderDetail.OperationFact> facts = new ArrayList<>();
        if (events != null) {
            facts.addAll(events.stream().map(event -> toOperationFact(event, activeOrderId)).toList());
        }
        if (maintenanceAudits != null) {
            facts.addAll(maintenanceAudits.stream()
                    .map(audit -> toMaintenanceOperationFact(audit, activeOrderId))
                    .toList());
        }
        return facts.stream()
                .sorted(Comparator.comparing(MesTeamLeaderActiveOrderDetail.OperationFact::getOccurredAt,
                                Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(MesTeamLeaderActiveOrderDetail.OperationFact::getId,
                                Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    private MesTeamLeaderActiveOrderDetail.OperationFact toMaintenanceOperationFact(
            MesProcessPoolTeamMaintenanceAuditDO audit, Long activeOrderId) {
        if (audit == null || audit.getId() == null || audit.getAuditTime() == null
                || audit.getOperatorUserId() == null || audit.getResultStatus() == null
                || !Objects.equals(activeOrderId, audit.getTargetId())
                || !"ACTIVE_ORDER".equals(audit.getTargetType())) {
            throw new IllegalStateException("ACTIVE_ORDER_OPERATION_FACT_INCOMPLETE");
        }
        AdminUserDO operator = adminUserService.getUser(audit.getOperatorUserId());
        if (operator == null || operator.getNickname() == null || operator.getNickname().isBlank()) {
            throw new IllegalStateException("ACTIVE_ORDER_OPERATION_FACT_ACTOR_MISSING");
        }
        return new MesTeamLeaderActiveOrderDetail.OperationFact()
                .setId(audit.getId())
                .setOperationType(requireTextValue(audit.getActionType(), activeOrderId))
                .setOperationName(requireTextValue(audit.getChangeSummary(), activeOrderId))
                .setSourceType(requireTextValue(audit.getTargetType(), activeOrderId))
                .setSourceId(String.valueOf(audit.getTargetId()))
                .setActorUserId(audit.getOperatorUserId())
                .setActorName(operator.getNickname())
                .setResultStatus(audit.getResultStatus())
                .setOccurredAt(audit.getAuditTime());
    }

    private MesTeamLeaderActiveOrderDetail.OperationFact toOperationFact(
            MesProEdhrOperationAuditEventDO event, Long activeOrderId) {
        if (event != null && "ACTIVE_ORDER_ACTION".equals(event.getObjectType())) {
            if (!String.valueOf(activeOrderId).equals(event.getObjectId()))
                throw new IllegalStateException("操作日志与活跃订单不一致");
            return toActionOperationFact(event);
        }
        if (event != null && "ACTIVE_ORDER_DOSSIER".equals(event.getObjectType())) {
            return toDossierOperationFact(event, activeOrderId);
        }
        // Deletion evidence identifies the removed file; there is no file snapshot after deletion.
        boolean dossierDeletion = event != null && "ACTIVE_ORDER_DOSSIER_FILE".equals(event.getObjectType())
                && "DOSSIER_DELETE".equals(event.getOperationType());
        String sourceSnapshotHash = event == null ? null
                : dossierDeletion ? event.getBeforeSummaryHash() : event.getAfterSummaryHash();
        if (event == null || event.getId() == null || event.getOccurredAt() == null
                || event.getActorUserId() == null || event.getResultStatus() == null
                || sourceSnapshotHash == null || sourceSnapshotHash.isBlank()
                || event.getMetadataJson() == null || event.getMetadataJson().isBlank()) {
            throw new IllegalStateException("ACTIVE_ORDER_OPERATION_FACT_INCOMPLETE"
                    + " eventId=" + (event == null ? null : event.getId())
                    + " objectType=" + (event == null ? null : event.getObjectType())
                    + " objectId=" + (event == null ? null : event.getObjectId())
                    + " operationType=" + (event == null ? null : event.getOperationType())
                    + " actorUserId=" + (event == null ? null : event.getActorUserId())
                    + " resultStatus=" + (event == null ? null : event.getResultStatus())
                    + " occurredAt=" + (event == null ? null : event.getOccurredAt())
                    + " afterSummaryHashPresent=" + (event != null
                    && event.getAfterSummaryHash() != null
                    && !event.getAfterSummaryHash().isBlank())
                    + " metadataPresent=" + (event != null
                    && event.getMetadataJson() != null
                    && !event.getMetadataJson().isBlank()));
        }
        JSONObject metadata = JSON.parseObject(event.getMetadataJson());
        Long metadataActiveOrderId = metadata == null ? null : metadata.getLong("activeOrderId");
        if (!Objects.equals(metadataActiveOrderId, activeOrderId)) {
            throw new IllegalStateException("ACTIVE_ORDER_OPERATION_FACT_SOURCE_MISMATCH");
        }
        Long signatureId = signatureIdOf(metadata);
        if (Objects.equals(event.getOperationType(),
                cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowAuditEventType
                        .BATCH_RECORD_RELEASE_APPROVED)) {
            Long batchExecutionId = event.getBatchExecutionId();
            if (batchExecutionId == null || batchExecutionId <= 0) {
                throw new IllegalStateException("ACTIVE_ORDER_MARKET_RELEASE_BATCH_EXECUTION_ID_MISSING");
            }
            MesProEdhrReleaseTransactionDO transaction =
                    releaseTransactionMapper.selectByBatchExecutionId(batchExecutionId);
            if (transaction == null || transaction.getId() == null) {
                throw new IllegalStateException("ACTIVE_ORDER_MARKET_RELEASE_TRANSACTION_MISSING");
            }
            if (!Objects.equals(batchExecutionId, transaction.getBatchExecutionId())) {
                throw new IllegalStateException("ACTIVE_ORDER_MARKET_RELEASE_TRANSACTION_BATCH_MISMATCH");
            }
            Long metadataReleaseTransactionId = metadata == null ? null : metadata.getLong("releaseTransactionId");
            if (metadataReleaseTransactionId != null
                    && !Objects.equals(metadataReleaseTransactionId, transaction.getId())) {
                throw new IllegalStateException("ACTIVE_ORDER_MARKET_RELEASE_TRANSACTION_ID_MISMATCH");
            }
            signatureId = transaction.getApprovalSignatureId();
        }
        ElectronicSignatureEvidenceDTO signature = signatureId == null ? null : signatureQueryService.getById(signatureId);
        LocalDateTime signedAt = signature == null ? null : signature.signedAt();
        return new MesTeamLeaderActiveOrderDetail.OperationFact()
                .setId(event.getId())
                .setOperationType(requireTextValue(event.getOperationType(), activeOrderId))
                .setOperationName(requireTextValue(event.getActionName(), activeOrderId))
                .setHandoverFromName(metadata.getString("handoverFromName")).setHandoverToName(metadata.getString("handoverToName")).setHandoverReason(metadata.getString("handoverReason"))
                .setSourceType(requireTextValue(event.getObjectType(), activeOrderId))
                .setSourceId(requireTextValue(event.getObjectId(), activeOrderId))
                .setActorUserId(event.getActorUserId())
                .setActorName(requireTextValue(event.getActorUsername(), activeOrderId))
                .setSignatureId(signatureId)
                .setSignedAt(signedAt)
                .setBusinessOccurredAt(signature == null ? null : signature.businessOccurredAt())
                .setNonconformanceReason(metadata.getString("nonconformanceReason"))
                .setReviewMaterialUrl(metadata.getString("reviewMaterialUrl"))
                .setReviewMaterialFileId(reviewMaterialFileIdOf(metadata))
                .setReviewMaterialsJson(metadata.getString("reviewMaterialsJson"))
                .setReviewOpinion(metadata.getString("reviewOpinion"))
                .setDisposition(metadata.getString("disposition"))
                .setQaSignature(metadata.getString("qaSignature"))
                .setQaUserId(metadata.getLong("qaUserId"))
                .setResultStatus(event.getResultStatus())
                .setOccurredAt(event.getOccurredAt())
                .setSourceSnapshotHash(sourceSnapshotHash);
    }

    private MesTeamLeaderActiveOrderDetail.OperationFact toDossierOperationFact(
            MesProEdhrOperationAuditEventDO event, Long activeOrderId) {
        // Responsibility events carry task/category metadata and an audit-chain hash, not
        // a production-state snapshot or a signed display-name snapshot. Keep that contract
        // explicit; do not invent either snapshot from today's order or user directory.
        JSONObject metadata = JSON.parseObject(event.getMetadataJson());
        if (event.getId() == null || event.getOccurredAt() == null || event.getActorUserId() == null
                || event.getActorUserId() <= 0 || !"SUCCESS".equals(event.getResultStatus())
                || !String.valueOf(activeOrderId).equals(event.getObjectId())
                || event.getWorkTaskId() == null || event.getWorkTaskId() <= 0
                || event.getAuditHash() == null || !event.getAuditHash().matches("[a-f0-9]{64}")
                || !List.of("DOSSIER_ASSIGN", "DOSSIER_REASSIGN", "DOSSIER_COMPLETE").contains(event.getOperationType())
                || metadata == null || !Objects.equals(activeOrderId, metadata.getLong("activeOrderId"))
                || metadata.getLong("assigneeUserId") == null || metadata.getLong("assigneeUserId") <= 0
                || !List.of("INCOMING_INSPECTION_FILE", "STERILIZATION_FILE", "FINISHED_PRODUCT_FILE", "OTHER_FILE")
                        .contains(metadata.getString("categoryKey"))) {
            throw new IllegalStateException("ACTIVE_ORDER_DOSSIER_OPERATION_FACT_INCOMPLETE");
        }
        if ("DOSSIER_COMPLETE".equals(event.getOperationType())
                && (metadata.getLong("attachmentId") == null || metadata.getLong("attachmentId") <= 0
                || !Objects.equals(event.getActorUserId(), metadata.getLong("assigneeUserId")))) {
            throw new IllegalStateException("ACTIVE_ORDER_DOSSIER_COMPLETION_FACT_INCOMPLETE");
        }
        return new MesTeamLeaderActiveOrderDetail.OperationFact().setId(event.getId())
                .setOperationType(event.getOperationType())
                .setOperationName(requireTextValue(event.getActionName(), activeOrderId))
                .setSourceType(event.getObjectType()).setSourceId(event.getObjectId())
                .setActorUserId(event.getActorUserId()).setActorName(event.getActorUsername() == null
                        ? "用户ID：" + event.getActorUserId() : event.getActorUsername())
                .setResultStatus(event.getResultStatus()).setOccurredAt(event.getOccurredAt());
    }

    private MesTeamLeaderActiveOrderDetail.OperationFact toActionOperationFact(MesProEdhrOperationAuditEventDO event) {
        if (event.getId() == null || event.getActorUserId() == null || event.getActorUsername() == null
                || event.getActorUsername().isBlank() || event.getOccurredAt() == null
                || event.getAuditHash() == null || !event.getAuditHash().matches("[a-f0-9]{64}")
                || event.getActionName() == null || !event.getActionName().matches(".*[\\p{IsHan}].*"))
            throw new IllegalStateException("操作日志缺少操作人、中文动作、时间或审计凭证");
        var metadata = JSON.parseObject(event.getMetadataJson());
        String name = event.getActionName();
        if (metadata != null && metadata.getInteger("roundNo") != null)
            name += "（第" + metadata.getInteger("roundNo") + "轮）";
        return new MesTeamLeaderActiveOrderDetail.OperationFact().setId(event.getId())
                .setSourceType(event.getObjectType()).setSourceId(event.getObjectId())
                .setOperationType(event.getOperationType()).setOperationName(name)
                .setActorUserId(event.getActorUserId()).setActorName(event.getActorUsername())
                .setResultStatus(event.getResultStatus()).setOccurredAt(event.getOccurredAt());
    }

    private Long reviewMaterialFileIdOf(JSONObject metadata) {
        if (metadata == null) {
            return null;
        }
        Long fileId = metadata.getLong("reviewMaterialFileId");
        if (fileId != null && fileId > 0) {
            return fileId;
        }
        String materialsJson = metadata.getString("reviewMaterialsJson");
        if (materialsJson == null || materialsJson.isBlank()) {
            return null;
        }
        JSONObject payload = JSON.parseObject(materialsJson);
        JSONArray activeMaterials = payload == null ? null : payload.getJSONArray("activeMaterials");
        if (activeMaterials == null || activeMaterials.isEmpty()) {
            return null;
        }
        JSONObject firstMaterial = activeMaterials.getJSONObject(0);
        Long parsedFileId = firstMaterial == null ? null : firstMaterial.getLong("fileId");
        return parsedFileId != null && parsedFileId > 0 ? parsedFileId : null;
    }

    private Long signatureIdOf(JSONObject metadata) {
        if (metadata == null) {
            return null;
        }
        Object value = metadata.get("signatureId");
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text && !text.isBlank() && !"NOT_APPLICABLE".equals(text)) {
            return Long.valueOf(text);
        }
        return null;
    }

    private enum PqcSignaturePurpose { READ_PROJECTION, FORMAL_CONSUMPTION }

    private void attachPqcProductionRelease(MesTeamLeaderActiveOrderDetail detail,
            MesProcessPoolActiveOrderReleaseApplicationDO application, PqcSignaturePurpose purpose) {
        if (application == null || !"APPROVE".equals(application.getPqcDecision())) return;
        if (application.getBatchExecutionId() == null
                || application.getBatchExecutionId() <= 0
                || application.getDossierSummaryJson() == null
                || application.getDossierSummaryJson().isBlank()) {
            throw new IllegalStateException("PQC_RELEASE_SIGNATURE_RECEIPT_MISSING");
        }
        JSONObject dossier = JSON.parseObject(application.getDossierSummaryJson());
        Long signatureId = dossier == null ? null : dossier.getLong("signatureId");
        if (signatureId == null || signatureId <= 0) {
            throw new IllegalStateException("PQC_RELEASE_SIGNATURE_ID_MISSING");
        }
        ElectronicSignatureEvidenceDTO signature = signatureQueryService.getById(signatureId);
        if (signature == null || !Objects.equals(signature.id(), signatureId)) {
            throw new IllegalStateException("PQC_RELEASE_SIGNATURE_RECORD_MISSING");
        }
        var task = MesActiveOrderSignatureEvidenceService.readPqcTask(workTaskMapper, application.getPqcReleaseWorkTaskId());
        var batch = MesActiveOrderSignatureEvidenceService.readPqcBatch(batchExecutionMapper, application.getBatchExecutionId());
        MesActiveOrderSignatureEvidenceService.requirePqcPersistedBinding(detail, application, task, batch, signature);
        ElectronicSignatureVerificationDTO verification = signatureQueryService.verifyEvidence(signatureId);
        MesActiveOrderSignatureEvidenceService.requirePqcReadBinding(detail, application, task, batch, signature, verification);
        MesActiveOrderSignatureEvidenceService.requireVerification(signature, verification);
        if (purpose == PqcSignaturePurpose.FORMAL_CONSUMPTION) {
            MesActiveOrderSignatureEvidenceService.requirePqcIdentity(detail, application, task, batch, signature);
            MesActiveOrderSignatureEvidenceService.requirePqcCanonical(signature, verifiedSignatureFacts.requireVerifiedFact(signatureId));
            if (!"VALID".equals(verification.verificationStatus())
                    || !Objects.equals(verification.calculatedEvidenceHash(), signature.evidenceHash())) {
                throw new IllegalStateException("PQC_RELEASE_SIGNATURE_VERIFICATION_NOT_VALID");
            }
        }
        detail.setPqcProductionRelease(new MesTeamLeaderActiveOrderDetail.PqcProductionReleaseSummary()
                .setStatus(application.getApplicationStatus())
                .setStatusLabel("已生产放行")
                .setSignature(MesActiveOrderSignatureEvidenceService.pqcReadProjection(signature, verification)));
    }

    private MesTeamLeaderActiveOrderDetail.MaterialLossUnitSource resolveMaterialLossUnitSource(
            MesProcessPoolActiveOrderDO order, MesTeamLeaderActiveOrderDetail detail, boolean archivedFormalSource,
            MesFormalProductionPickListSourceResolver.CompletionSources inspectedPicks) {
        Set<String> codes = displayedLossMaterialCodes(detail);
        if (codes.isEmpty()) return null;
        if (detail.isCompletionPickSnapshotPresent()) {
            var units = codes.stream().map(code -> {
                var actual = lossSourceCode(detail, code);
                var item = detail.getInputMaterialUsages().stream().filter(usage -> usage.getMaterialCode().equals(actual)).findFirst();
                return new MesTeamLeaderActiveOrderDetail.MaterialLossUnit(code, item.map(usage -> usage.getUnitName()).orElse(null),
                        item.map(usage -> Boolean.TRUE.equals(usage.getUnitConflict())).orElse(false));
            }).toList();
            boolean unverified = units.stream().anyMatch(unit -> unit.unitName() == null || unit.unitConflict());
            return new MesTeamLeaderActiveOrderDetail.MaterialLossUnitSource("COMPLETION_FROZEN", unverified ? "UNVERIFIED" : "AVAILABLE",
                    unverified ? "完工冻结领料中的损耗物料单位缺失、未匹配或冲突，未能核对" : "物料损耗单位取自完工冻结领料", units);
        }
        if (archivedFormalSource || !"ACTIVE".equals(order.getActiveStatus()) || !"ACTIVE".equals(order.getBusinessStatus())) {
            return new MesTeamLeaderActiveOrderDetail.MaterialLossUnitSource("UNVERIFIED", "UNVERIFIED",
                    "缺少完工冻结领料，历史物料损耗单位未能核对", List.of());
        }
        // This existing inspection is local and read-only. No completion prerequisite or ERP sync is requested.
        // Identity, tenant and technical failures propagate. Only returned business exceptions are displayed here.
        var inspected = inspectedPicks != null ? inspectedPicks : lossUnitPickSources.inspectForCompletion(order, false);
        if (!inspected.exceptions().isEmpty()) {
            String message = inspected.exceptions().stream().map(item -> switch (item.code()) {
                case "PICK_LIST_UNAPPROVED" -> "当前领料存在未审核单据，物料损耗单位未能核对";
                case "PICK_LIST_MATERIAL_MISSING" -> "当前领料缺少物料编码，物料损耗单位未能核对";
                default -> throw new IllegalStateException("Unexpected loss unit source issue: " + item.code());
            }).distinct().collect(Collectors.joining("；"));
            return new MesTeamLeaderActiveOrderDetail.MaterialLossUnitSource("CURRENT_PICK", "UNVERIFIED", message, List.of());
        }
        return currentPickLossUnits(detail, codes, inspected.sources());
    }

    private static String lossSourceCode(MesTeamLeaderActiveOrderDetail detail, String code) {
        String actual = null;
        for (var process : detail.getProcesses()) {
            for (var input : process.getInputMaterials()) {
                if (!code.equals(input.getMaterialCode())) continue;
                var parts = input.getReplacements();
                if (parts != null && (parts.size() != 1 || parts.get(0).shared())) return null;
                var source = parts == null ? code : parts.get(0).materialCode();
                if (actual != null && !actual.equals(source)) return null;
                actual = source;
            }
        }
        return actual == null ? code : actual;
    }

    private static MesTeamLeaderActiveOrderDetail.MaterialLossUnitSource currentPickLossUnits(MesTeamLeaderActiveOrderDetail detail, Set<String> codes,
            List<MesFormalProductionPickListSourceResolver.Source> sources) {
        List<MesTeamLeaderActiveOrderDetail.MaterialLossUnit> units = codes.stream().map(code -> {
            var actual = lossSourceCode(detail, code);
            var items = sources.stream().flatMap(source -> source.items().stream())
                    .filter(item -> actual != null && actual.equals(trimToNull(item.getMaterialNumber()))).toList();
            var names = items.stream().map(item -> trimToNull(item.getUnitName()))
                    .filter(Objects::nonNull).distinct().toList();
            boolean missing = items.isEmpty() || items.stream().anyMatch(item -> trimToNull(item.getUnitName()) == null);
            return new MesTeamLeaderActiveOrderDetail.MaterialLossUnit(code,
                    !missing && names.size() == 1 ? names.get(0) : null, names.size() > 1);
        }).toList();
        boolean unverified = units.stream().anyMatch(unit -> unit.unitName() == null || unit.unitConflict());
        return new MesTeamLeaderActiveOrderDetail.MaterialLossUnitSource("CURRENT_PICK", unverified ? "UNVERIFIED" : "AVAILABLE",
                unverified ? "当前正式领料中的损耗物料单位缺失、未匹配或冲突，未能核对" : "在制物料损耗单位取自当前正式领料", units);
    }

    private static Set<String> displayedLossMaterialCodes(MesTeamLeaderActiveOrderDetail detail) {
        if (detail.getFormalLossSummary() == null || "INVALID".equals(detail.getFormalLossSummary().getStatus())) return Set.of();
        Set<String> codes = new LinkedHashSet<>();
        record LossReason(Long id, String code, String name) {}
        for (var source : detail.getFormalLossSummary().getSources()) {
            // 一笔报工可按物料分别上报同一原因。只在当前事件内汇总，核对后再查领料单位。
            Map<LossReason, BigDecimal> expected = new LinkedHashMap<>();
            for (var reason : source.getLossDetails()) {
                if (reason.getQuantity() == null || reason.getQuantity().signum() <= 0) continue;
                expected.merge(new LossReason(reason.getReasonId(), reason.getReasonCode(), reason.getReasonName()),
                        reason.getQuantity(), BigDecimal::add);
            }
            for (var process : detail.getProcesses()) {
                if (!Objects.equals(source.getRouteProcessId(), process.getRouteProcessId())
                        || !Objects.equals(source.getProcessId(), process.getProcessId())) continue;
                for (var submission : process.getSubmissions()) {
                    if (submission.getEventId() == null || !submission.getEventId().toString().equals(source.getEventId())) continue;
                    for (var entry : expected.entrySet()) {
                        var reason = entry.getKey();
                        Set<String> reasonCodes = new LinkedHashSet<>();
                        BigDecimal total = BigDecimal.ZERO;
                        for (var material : submission.getMaterials()) {
                            for (var loss : material.getLossDetails()) {
                                if (!Objects.equals(reason.id(), loss.getReasonId())
                                        || !Objects.equals(reason.code(), loss.getReasonCode())
                                        || !Objects.equals(reason.name(), loss.getReasonName())
                                        || loss.getQuantity() == null || loss.getQuantity().signum() < 0) continue;
                                total = total.add(loss.getQuantity());
                                String code = trimToNull(material.getMaterialCode());
                                if (code != null) reasonCodes.add(code);
                            }
                        }
                        if (total.compareTo(entry.getValue()) == 0) codes.addAll(reasonCodes);
                    }
                }
            }
        }
        return codes;
    }

    private FormalInputSourceSnapshot resolveInputSourceSnapshot(MesProcessPoolActiveOrderDO activeOrder,
                                                                 Long activeOrderId) {
        MesProcessPoolActiveOrderCompletionBackfillDO backfill = backfillMapper.selectByActiveOrderAndType(
                activeOrderId, MesProcessPoolActiveOrderCompletionBackfillDO.TYPE_BATCH_RECORD);
        return readCompletedSources(activeOrder, backfill);
    }

    private MesFormalProductionPickListSourceResolver.CompletionSources attachInputMaterials(
            MesProcessPoolActiveOrderDO activeOrder, Long activeOrderId,
                                       Map<ProcessIdentity, ProcessAccumulator> accumulators,
                                       FormalInputSourceSnapshot inputSourceSnapshot,
                                       boolean archivedFormalSource, boolean preview) {
        // Route configuration and formal warehouse issues are separate evidence.
        // A same-code issue remains visible even when the route also produces that material.
        Map<ProcessIdentity, List<MesFrontlineProcessMaterial>> materialsByProcess = new LinkedHashMap<>();
        Map<Long, Set<String>> routeOutputProcesses = new LinkedHashMap<>();
        for (var entry : accumulators.entrySet()) {
            ProcessAccumulator accumulator = entry.getValue();
            MesTeamLeaderActiveOrderDetail.ProcessDetail process = accumulator.process;
            List<MesFrontlineProcessMaterial> frozenMaterials = archivedFormalSource
                    ? processMaterialService.listArchivedFrozenMaterials(activeOrderId, activeOrder.getRouteId(),
                    process.getRouteProcessId(), process.getProcessId())
                    : processMaterialService.listFrozenMaterials(activeOrderId, activeOrder.getRouteId(),
                    process.getRouteProcessId(), process.getProcessId());
            materialsByProcess.put(entry.getKey(), frozenMaterials);
            frozenMaterials.stream()
                    .filter(material -> MesFrontlineProcessMaterial.ROLE_OUTPUT.equals(material.materialRole()))
                    .forEach(material -> routeOutputProcesses
                            .computeIfAbsent(material.materialId(), ignored -> new LinkedHashSet<>())
                            .add(process.getProcessName()));
        }
        boolean mapped = !OrderPickSelection.manual(OrderPickSelection.read(activeOrder.getPickSelectionJson()))
                && materialsByProcess.values().stream().flatMap(List::stream).anyMatch(m -> m.replacements() != null);
        MappedMaterialEvidence evidence = null;
        MesFormalProductionPickListSourceResolver.CompletionSources inspected = null;
        if (mapped && inputSourceSnapshot != null) {
            evidence = MappedMaterialEvidence.frozen(inputSourceSnapshot.sources());
        } else if (mapped && preview) {
            inspected = lossUnitPickSources.inspectForCompletion(activeOrder, false);
            evidence = MappedMaterialEvidence.preview(inspected.sources(),
                    replacementSupplements.readSources(activeOrder.getWorkOrderId()), lotRegistry, false);
        }
        Set<String> conflicts = materialsByProcess.values().stream().flatMap(List::stream)
                .filter(m -> m.replacements() != null).flatMap(m -> m.replacements().conflicts().stream())
                .collect(Collectors.toSet());
        final var replacementEvidence = evidence;
        var mappedSupplements = new ArrayList<MesTeamLeaderActiveOrderDetail.SupplementMaterialDetail>();
        for (var entry : accumulators.entrySet()) {
            List<MesTeamLeaderActiveOrderDetail.InputMaterialDetail> inputMaterials =
                    materialsByProcess.get(entry.getKey()).stream()
                            .filter(material -> MesFrontlineProcessMaterial.ROLE_INPUT.equals(material.materialRole()))
                            .map(material -> {
                                if (mapped && material.replacements() != null) {
                                    var input = toInputMaterialDetail(material);
                                    if (replacementEvidence != null) {
                                        var result = replacementEvidence.forInput(material.replacements(), material.materialId(),
                                                inputSourceSnapshot != null);
                                        MappedMaterialEvidence.apply(input, result,
                                                inputSourceSnapshot == null ? null : inputSourceSnapshot.sourceSnapshotHash());
                                    }
                                    return input;
                                }
                                if (mapped && conflicts.contains(material.materialCode())) {
                                    return toInputMaterialDetail(material).setReplacements(List.of())
                                            .setSourceMatchWarning("物料 " + material.materialCode() + " 去向待核对");
                                }
                                var detail = toCompletedInputMaterialDetail(material, inputSourceSnapshot);
                                var outputProcesses = routeOutputProcesses.get(material.materialId());
                                if (outputProcesses != null) {
                                    detail.setRouteOutputProcessNames(List.copyOf(outputProcesses));
                                    if (detail.getSourcePickListItemIds().isEmpty()) detail.setSourceMatchWarning(null);
                                }
                                return detail;
                            })
                            .toList();
            entry.getValue().setInputMaterials(inputMaterials);
            if (mapped) {
                var supplements = MappedMaterialEvidence.supplementDetails(inputMaterials);
                entry.getValue().setSupplementMaterials(supplements);
                mappedSupplements.addAll(supplements);
            }
        }
        if (!mappedSupplements.isEmpty()) {
            var codes = mappedSupplements.stream().map(row -> row.getMaterialCode()).collect(Collectors.toSet());
            var masters = itemMapper.selectListByCodes(codes).stream()
                    .collect(Collectors.toMap(MesMdItemDO::getCode, Function.identity()));
            for (var row : mappedSupplements) {
                var item = masters.get(row.getMaterialCode());
                if (item != null) row.setMaterialId(item.getId()).setMaterialSpecification(item.getSpecification());
            }
        }
        return inspected;
    }

    private void attachPickListMetadata(MesTeamLeaderActiveOrderDetail detail, OrderPickSelection selection,
                                        Map<String, InputMaterialUsageAccumulator> usagesByCode, boolean completed) {
        Long activeOrderId = detail.getActiveOrderId();
        List<MesTeamLeaderActiveOrderDetail.InputMaterialDetail> materials = new ArrayList<>();
        materials.addAll(detail.getInputMaterialUsages());
        // 替换行自带逐行原单证据。仅直接领用的物料可用工艺原码查单据。
        detail.getProcesses().forEach(process -> process.getInputMaterials().stream()
                .filter(input -> input.getReplacements() == null).forEach(materials::add));
        List<Long> pickListIds = materials.stream()
                .flatMap(material -> material.getSourcePickListIds().stream())
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (pickListIds.isEmpty()) {
            return;
        }
        var selected = OrderPickSelection.manual(selection) ? selection.source() : null;
        List<ErpKingdeeProductionPickListDO> headers = selected == null ? pickListMapper.selectBatchIds(pickListIds) : List.of(selected.header());
        Map<Long, ErpKingdeeProductionPickListDO> headersById = headers.stream()
                .collect(Collectors.toMap(ErpKingdeeProductionPickListDO::getId, Function.identity(),
                        (left, right) -> left));
        if (headersById.size() != pickListIds.size()) {
            throw invalidCompletedInput(activeOrderId, "领料单正式表头缺失：" + pickListIds);
        }
        List<ErpKingdeeProductionPickListItemDO> items = selected == null ? pickListItemMapper.selectListByPickListIds(pickListIds) : selected.items();
        Map<Long, List<String>> productionOrderNosByPickListId = items.stream()
                .filter(item -> item.getProductionPickListId() != null)
                .collect(Collectors.groupingBy(ErpKingdeeProductionPickListItemDO::getProductionPickListId,
                        LinkedHashMap::new,
                        Collectors.mapping(ErpKingdeeProductionPickListItemDO::getProductionOrderNo,
                                Collectors.filtering(Objects::nonNull, Collectors.toList()))));
        for (MesTeamLeaderActiveOrderDetail.InputMaterialDetail material : materials) {
            material.setSourcePickListDocuments(material.getSourcePickListIds().stream().map(pickListId -> {
                var header = headersById.get(pickListId);
                if (header == null) throw invalidCompletedInput(activeOrderId, "领料单正式表头缺失：" + pickListId);
                var document = new MesTeamLeaderActiveOrderDetail.SourcePickListDocument()
                        .setId(pickListId).setDocumentStatus(header.getDocumentStatus()).setBillDate(header.getBillDate())
                        .setProductionOrderNos(productionOrderNosByPickListId.getOrDefault(pickListId, List.of())
                                .stream().distinct().toList());
                // Before completion only a manually registered, single-document issue has process evidence.
                if (!completed && selected != null) {
                    return document.setBillNo(selection.billNo()).setBatchCodes(material.getBatchCodes())
                            .setActualQuantity(material.getActualQuantity()).setSourcePickListItemIds(material.getSourcePickListItemIds());
                }
                var usage = usagesByCode.get(material.getMaterialCode());
                var issue = usage == null ? null : usage.issuesByDocument.get(pickListId);
                if (issue == null) {
                    throw invalidCompletedInput(activeOrderId, "缺少领料单实发明细：" + pickListId + "/" + material.getMaterialCode());
                }
                return document.setBillNo(issue.billNo).setBatchCodes(List.copyOf(issue.batches))
                        .setActualQuantity(issue.actualQuantity).setSourcePickListItemIds(List.copyOf(issue.itemIds));
            }).toList());
        }
    }

    private FormalInputSourceSnapshot readCompletedSources(MesProcessPoolActiveOrderDO order,
                                                           MesProcessPoolActiveOrderCompletionBackfillDO backfill) {
        if (backfill == null) return null; // Completion has not materialized formal inputs yet.
        JSONObject payload = JSON.parseObject(backfill.getPayloadJson());
        if (!Objects.equals(order.getId(), backfill.getActiveOrderId())
                || !Objects.equals(order.getWorkOrderId(), backfill.getWorkOrderId())
                || !"SUCCESS".equals(backfill.getStatus()) || payload == null
                || !"SUCCESS".equals(payload.getString("status"))
                || !"BATCH_RECORD".equals(payload.getString("type"))
                || trimToNull(backfill.getSourceSnapshotHash()) == null
                || !Objects.equals(backfill.getSourceSnapshotHash(), payload.getString("sourceSnapshotHash"))) {
            throw invalidCompletedInput(order.getId(), "完工领料回填身份或状态不一致");
        }
        JSONObject sources = JSON.parseObject(payload.getString("formalSourceSnapshot"));
        JSONObject orderBinding = sources == null ? null : sources.getJSONObject("activeOrderBinding");
        if (orderBinding == null || !Objects.equals(order.getId(), orderBinding.getLong("id"))
                || !Objects.equals(order.getWorkOrderId(), orderBinding.getLong("workOrderId"))
                || sources.getJSONArray("pickListBindings") == null
                || sources.getJSONObject("pickListBindingItems") == null) {
            throw invalidCompletedInput(order.getId(), "完工领料回填缺少正式来源");
        }
        return new FormalInputSourceSnapshot(order.getId(), sources, backfill.getSourceSnapshotHash());
    }

    private MesTeamLeaderActiveOrderDetail.InputMaterialDetail toCompletedInputMaterialDetail(
            MesFrontlineProcessMaterial material, FormalInputSourceSnapshot inputSourceSnapshot) {
        var detail = toInputMaterialDetail(material);
        if (inputSourceSnapshot == null) return detail;
        JSONObject sources = inputSourceSnapshot.sources();
        Set<String> batches = new java.util.TreeSet<>();
        Set<Long> pickIds = new java.util.TreeSet<>();
        Set<String> pickNos = new java.util.TreeSet<>();
        Set<Long> itemIds = new java.util.TreeSet<>();
        BigDecimal requested = BigDecimal.ZERO, actual = BigDecimal.ZERO, baseActual = BigDecimal.ZERO;
        JSONObject rowsByBinding = sources.getJSONObject("pickListBindingItems");
        for (Object rawHeader : sources.getJSONArray("pickListBindings")) {
            JSONObject header = (JSONObject) rawHeader;
            var rows = rowsByBinding.getJSONArray(header.getString("id"));
            if (rows == null) throw invalidCompletedInput(inputSourceSnapshot.activeOrderId(), "完工领料回填缺少来源明细");
            for (Object rawItem : rows) {
                JSONObject item = (JSONObject) rawItem;
                if (!Objects.equals(material.materialCode(), trimToNull(item.getString("materialNumber")))) continue;
                String lot = trimToNull(item.getString("lotNumber"));
                String billNo = trimToNull(header.getString("sourceBillNo"));
                Long pickId = header.getLong("pickListId"), itemId = item.getLong("pickListItemId");
                BigDecimal itemActualQuantity = item.getBigDecimal("actualQuantity");
                if (lot == null || billNo == null || pickId == null || itemId == null
                        || itemActualQuantity == null || !itemIds.add(itemId)) {
                    throw invalidCompletedInput(inputSourceSnapshot.activeOrderId(), "完工输入物料批号或来源身份缺失、重复：" + material.materialCode());
                }
                batches.add(lot);
                pickIds.add(pickId);
                pickNos.add(billNo);
                if (item.getBigDecimal("requestedQuantity") != null) requested = requested.add(item.getBigDecimal("requestedQuantity"));
                actual = actual.add(itemActualQuantity);
                if (item.getBigDecimal("baseActualQuantity") != null) baseActual = baseActual.add(item.getBigDecimal("baseActualQuantity"));
            }
        }
        if (batches.isEmpty()) {
            // Keep the frozen material and the actual order-level issues separate; a mismatch is advisory.
            return detail.setSourceMatchWarning("冻结工艺输入物料 " + material.materialCode()
                    + " 未匹配正式领料记录，请核对用料。");
        }
        return detail.setBatchCodes(List.copyOf(batches)).setSourcePickListIds(List.copyOf(pickIds))
                .setSourcePickListNos(List.copyOf(pickNos)).setSourcePickListItemIds(List.copyOf(itemIds))
                .setRequestedQuantity(requested).setActualQuantity(actual).setBaseActualQuantity(baseActual)
                .setSourceSnapshotHash(inputSourceSnapshot.sourceSnapshotHash());
    }

    private Map<String, InputMaterialUsageAccumulator> resolveInputMaterialUsages(
            FormalInputSourceSnapshot inputSourceSnapshot) {
        if (inputSourceSnapshot == null) {
            return Map.of();
        }
        JSONObject sources = inputSourceSnapshot.sources();
        JSONArray headers = sources.getJSONArray("pickListBindings");
        JSONObject rowsByBinding = sources.getJSONObject("pickListBindingItems");
        if (headers == null || rowsByBinding == null) {
            throw invalidCompletedInput(inputSourceSnapshot.activeOrderId(), "订单级输入物料来源缺少正式领料明细");
        }
        Map<String, InputMaterialUsageAccumulator> usagesByCode = new LinkedHashMap<>();
        Map<Long, String> ownerByItemId = new LinkedHashMap<>();
        var mappedItems = FrozenReplacementLots.mappedPickIds(sources);
        for (Object rawHeader : headers) {
            if (!(rawHeader instanceof JSONObject header)) {
                throw invalidCompletedInput(inputSourceSnapshot.activeOrderId(), "订单级输入物料来源表头结构无效");
            }
            JSONArray rows = rowsByBinding.getJSONArray(header.getString("id"));
            if (rows == null) {
                throw invalidCompletedInput(inputSourceSnapshot.activeOrderId(), "订单级输入物料来源缺少表体明细");
            }
            for (Object rawItem : rows) {
                if (!(rawItem instanceof JSONObject item)) {
                    throw invalidCompletedInput(inputSourceSnapshot.activeOrderId(), "订单级输入物料来源表体结构无效");
                }
                String materialCode = trimToNull(item.getString("materialNumber"));
                if (materialCode == null) {
                    throw invalidCompletedInput(inputSourceSnapshot.activeOrderId(), "订单级输入物料来源缺少物料编码");
                }
                // A frozen source line has one owner even if its bill or material was mislabelled.
                Long itemId = item.getLong("pickListItemId");
                if (itemId == null) {
                    throw invalidCompletedInput(inputSourceSnapshot.activeOrderId(), "订单级输入物料来源缺少领料明细 ID：" + materialCode);
                }
                String owner = header.getString("sourceBillNo") + "/" + materialCode;
                String previous = ownerByItemId.putIfAbsent(itemId, owner);
                if (previous != null) {
                    throw invalidCompletedInput(inputSourceSnapshot.activeOrderId(),
                            "订单级输入物料来源重复：领料明细 ID " + itemId + "，" + previous + " 与 " + owner);
                }
                usagesByCode.computeIfAbsent(materialCode, InputMaterialUsageAccumulator::new)
                        .add(inputSourceSnapshot.activeOrderId(), header, itemId, item, inputSourceSnapshot.sourceSnapshotHash(),
                                mappedItems.contains(itemId));
            }
        }
        return usagesByCode;
    }

    private static RuntimeException invalidCompletedInput(Long activeOrderId, String reason) {
        return exception(cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING, activeOrderId, reason);
    }

    private Map<Long, ErpKingdeeProductionReplenishmentListDO> loadReplenishmentHeaders(
            Long workOrderId, Long activeOrderId, List<ErpKingdeeProductionReplenishmentListItemDO> items) {
        boolean localTest = localSources.validateOrderId(workOrderId, false);
        List<Long> headerIds = items.stream()
                .map(ErpKingdeeProductionReplenishmentListItemDO::getProductionReplenishmentListId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (headerIds.isEmpty()) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        List<ErpKingdeeProductionReplenishmentListDO> headers = replenishmentListMapper.selectBatchIds(headerIds);
        Map<Long, ErpKingdeeProductionReplenishmentListDO> headersById = mapById(headers,
                ErpKingdeeProductionReplenishmentListDO::getId, activeOrderId, "replenishmentList");
        if (!headersById.keySet().containsAll(headerIds)) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        for (ErpKingdeeProductionReplenishmentListDO header : headersById.values()) {
            requireText(header.getSourceBillNo(), activeOrderId);
            if (!(localTest ? MesLocalTestRunSourceGuard.STATUS.equals(header.getDocumentStatus())
                    && MesLocalTestRunSourceGuard.SOURCE.equals(header.getSourceFormId())
                    : "C".equals(header.getDocumentStatus())
                    && !MesLocalTestRunSourceGuard.SOURCE.equals(header.getSourceFormId()))) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
            }
        }
        return headersById;
    }

    private Map<String, MesMdItemDO> loadMaterialByCode(Long activeOrderId,
                                                        List<ErpKingdeeProductionReplenishmentListItemDO> items) {
        Set<String> materialCodes = items.stream()
                .map(ErpKingdeeProductionReplenishmentListItemDO::getMaterialNumber)
                .map(MesTeamLeaderActiveOrderDetailServiceImpl::trimToNull)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (materialCodes.isEmpty()) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        Map<String, MesMdItemDO> result = new LinkedHashMap<>();
        Set<String> seenCodes = new java.util.HashSet<>();
        for (MesMdItemDO item : itemMapper.selectListByCodes(materialCodes)) {
            String materialCode = item.getCode();
            if (!seenCodes.add(materialCode)) {
                throw new com.baomidou.mybatisplus.core.exceptions.MybatisPlusException(
                        "Expected one material master per code: " + materialCode);
            }
            // 补料展示以正式补料单为来源，本地主数据仅补充可选的物料 ID。
            if (item.getId() != null && trimToNull(materialCode) != null) {
                result.put(materialCode, item);
            }
        }
        return result;
    }

    private Map<String, List<MesTeamLeaderActiveOrderDetail.SupplementMaterialDetail>> groupSupplementMaterials(
            Long activeOrderId,
            List<ErpKingdeeProductionReplenishmentListItemDO> items,
            Map<Long, ErpKingdeeProductionReplenishmentListDO> headersById,
            Map<String, MesMdItemDO> materialByCode) {
        Map<String, SupplementAccumulator> byMaterialAndSource = new LinkedHashMap<>();
        for (ErpKingdeeProductionReplenishmentListItemDO item : items) {
            String materialCode = trimToNull(item.getMaterialNumber());
            String lotNumber = trimToNull(item.getLotNumber());
            if (item.getId() == null || item.getProductionReplenishmentListId() == null
                    || materialCode == null || trimToNull(item.getMaterialName()) == null || lotNumber == null) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
            }
            ErpKingdeeProductionReplenishmentListDO header = headersById.get(item.getProductionReplenishmentListId());
            MesMdItemDO material = materialByCode.get(materialCode);
            if (header == null) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
            }
            String key = item.getProductionReplenishmentListId() + "|" + materialCode;
            byMaterialAndSource.computeIfAbsent(key, ignored -> new SupplementAccumulator(material, item))
                    .add(item, header);
        }
        Map<String, List<MesTeamLeaderActiveOrderDetail.SupplementMaterialDetail>> byMaterialCode =
                new LinkedHashMap<>();
        for (SupplementAccumulator accumulator : byMaterialAndSource.values()) {
            MesTeamLeaderActiveOrderDetail.SupplementMaterialDetail detail = accumulator.toDetail();
            byMaterialCode.computeIfAbsent(detail.getMaterialCode(), ignored -> new ArrayList<>()).add(detail);
        }
        return byMaterialCode;
    }

    private List<MesTeamLeaderActiveOrderDetail.PqcSubmissionDetail> readPqcSubmissions(MesProcessPoolActiveOrderDO activeOrder, Long activeOrderId,
                                      Long signatureId, Long revisionEventId,
                                      Map<Long, List<MesPqcResubmissionEvidence.Resubmission>> resubmissions) {
        List<MesPqcInspectionTaskDO> tasks = pqcTaskMapper.selectListByActiveOrderId(activeOrderId);
        if (tasks == null) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        List<MesPqcProcessInspectionAggregateDetailDO> details =
                pqcAggregateDetailMapper.selectListByActiveOrderId(activeOrderId);
        if (details == null) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        for (MesPqcProcessInspectionAggregateDetailDO detail : details) {
            if (detail == null || detail.getPqcTaskId() == null) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
            }
        }
        Map<Long, List<MesPqcProcessInspectionAggregateDetailDO>> detailsByTask = details.stream()
                .collect(Collectors.groupingBy(MesPqcProcessInspectionAggregateDetailDO::getPqcTaskId,
                        LinkedHashMap::new, Collectors.toList()));
        Set<Long> taskIds = tasks.stream().map(MesPqcInspectionTaskDO::getId).collect(Collectors.toSet());
        for (Long pqcTaskId : detailsByTask.keySet()) {
            if (pqcTaskId == null || !taskIds.contains(pqcTaskId)) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
            }
        }
        Map<Long, MesTeamLeaderActiveOrderEventPartyReadDO> eventPartiesById =
                loadEventParties(activeOrderId, tasks);
        if (signatureId != null) {
            tasks = tasks.stream().filter(task -> {
                Long submittedEventId = task.getSubmittedEventId();
                // A pending task has no submission and cannot own the requested signature.
                if (submittedEventId == null) return false;
                var party = eventPartiesById.get(submittedEventId);
                return party != null && (Objects.equals(signatureId, party.getSubmitterSignatureId())
                        || (!Boolean.TRUE.equals(party.getReviewerSimulated())
                            && Objects.equals(signatureId, party.getReviewerSignatureId()))
                        || (revisionEventId != null && Objects.equals(revisionEventId, party.getEventId())));
            }).toList();
        }
        if (tasks.isEmpty()) {
            return List.of();
        }
        Map<Long, MesQaInspectionRegulationProcessDO> qaProcessesById = mapById(
                qaProcessMapper.selectBatchIds(distinctIds(tasks, MesPqcInspectionTaskDO::getQaProcessId)),
                MesQaInspectionRegulationProcessDO::getId, activeOrderId, "qaProcess");
        Map<Long, PqcSubmittedSnapshot> submittedItemsByEventId =
                loadPqcSubmittedItemsByEventId(activeOrderId, tasks, resubmissions);
        Map<PqcSubmissionIdentity, PqcSubmissionAccumulator> pqcSubmissionAccumulators = new LinkedHashMap<>();
        boolean collapseStage1Copies = isStage1Simulation(activeOrder);
        Set<PqcStage1SubmissionDisplayIdentity> displayedStage1Identities = new LinkedHashSet<>();
        for (MesPqcInspectionTaskDO task : tasks) {
            if (task == null || task.getId() == null || task.getRouteProcessId() != null
                    || task.getProcessId() != null || task.getQaProcessId() == null
                    || trimToNull(task.getInspectionRuleKey()) == null) {
                throw exception(PRO_PQC_QA_SOURCE_SNAPSHOT_INVALID);
            }
            var itemPlan = MesPqcInspectionItemPlan.require(task);
            // 与放行校验一致：按项目生成的任务必须且只能绑定冻结计划中的该项目。
            if (trimToNull(task.getQaItemCode()) != null && !itemPlan.keySet().equals(Set.of(task.getQaItemCode()))) {
                throw exception(PRO_PQC_QA_SOURCE_SNAPSHOT_INVALID);
            }
            MesQaInspectionRegulationProcessDO qaProcess = qaProcessesById.get(task.getQaProcessId());
            if (qaProcess == null || !Objects.equals(qaProcess.getRegulationVersionId(), task.getRegulationVersionId())
                    || qaProcess.getProcessName() == null || qaProcess.getProcessName().isBlank()) {
                throw exception(PRO_PQC_QA_SOURCE_SNAPSHOT_INVALID);
            }
            List<MesPqcProcessInspectionAggregateDetailDO> taskDetails =
                    detailsByTask.getOrDefault(task.getId(), List.of());
            if (task.getSubmittedEventId() == null) {
                if (taskDetails.isEmpty()) {
                    continue;
                }
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
            }
            if (collapseStage1Copies
                    && !displayedStage1Identities.add(PqcStage1SubmissionDisplayIdentity.of(task))) {
                continue;
            }
            MesTeamLeaderActiveOrderEventPartyReadDO eventParty = eventPartiesById.get(task.getSubmittedEventId());
            PqcSubmissionIdentity submissionIdentity = new PqcSubmissionIdentity(
                    new ProcessIdentity(task.getRouteProcessId(), task.getProcessId()),
                    task.getQaProcessId(), trimToNull(task.getQaItemCode()), task.getInspectionRuleKey(),
                    task.getBusinessDate(), trimToNull(task.getShiftCode()), task.getRoundNo(),
                    task.getSubmittedEventId(), eventParty == null ? null : eventParty.getProductionEventId());
            pqcSubmissionAccumulators.computeIfAbsent(submissionIdentity,
                            ignored -> new PqcSubmissionAccumulator(task, qaProcess,
                                    isProductQaPqcSubmission(activeOrder, task, activeOrderId)))
                    .add(task, taskDetails, submittedItemsByEventId.get(task.getSubmittedEventId()), eventParty,
                            activeOrderId, resubmissions.getOrDefault(task.getSubmittedEventId(), List.of()));
        }
        List<PqcSubmissionAccumulator> orderedPqcSubmissions = arrangePqcSubmissionDisplayOrder(
                activeOrder, activeOrderId, pqcSubmissionAccumulators.values());
        // A disposition is separate from the original PQC result and reviewer signatures.
        var dispositions = concessionProgressResolver.closedDispositionsByTaskId(activeOrder, tasks);
        var submitted = tasks.stream().filter(task -> MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED.equals(task.getTaskStatus()))
                .map(MesPqcInspectionTaskDO::getId).collect(Collectors.toSet());
        return orderedPqcSubmissions.stream().map(submission -> {
            String disposition = dispositions.get(submission.firstTask.getId());
            if (disposition != null && !submission.pqcTaskIds.stream().map(dispositions::get).allMatch(disposition::equals)) {
                disposition = null;
            }
            return submission.toDetail(Map.of()).setQaClosedDisposition(disposition)
                    .setQaConcessionClosed("concession_release".equals(disposition)
                            && submitted.containsAll(submission.pqcTaskIds));
        }).toList();
    }

    private static List<PqcSubmissionAccumulator> arrangePqcSubmissionDisplayOrder(
            MesProcessPoolActiveOrderDO activeOrder, Long activeOrderId,
            Collection<PqcSubmissionAccumulator> submissions) {
        if (submissions == null || submissions.isEmpty()) {
            return List.of();
        }
        List<PqcSubmissionAccumulator> productProcesses = new ArrayList<>();
        List<PqcSubmissionAccumulator> commonPackagingProcesses = new ArrayList<>();
        for (PqcSubmissionAccumulator submission : submissions) {
            if (submission.productQaSource) {
                productProcesses.add(submission);
            } else {
                commonPackagingProcesses.add(submission);
            }
        }
        productProcesses.sort(Comparator
                .comparingInt((PqcSubmissionAccumulator submission) ->
                        requireQaProcessSort(submission, activeOrderId))
                .thenComparing(PqcSubmissionAccumulator::qaProcessId,
                        Comparator.nullsLast(Long::compareTo))
                .thenComparing(PqcSubmissionAccumulator::firstTaskId,
                        Comparator.nullsLast(Long::compareTo)));
        Comparator<PqcSubmissionAccumulator> packagingOrder = (a, b) -> QaProcessDisplayName.compareCommon(
                a.qaProcessDisplayName, a.qaProcessId(), b.qaProcessDisplayName, b.qaProcessId());
        commonPackagingProcesses.sort(packagingOrder
                .thenComparing(PqcSubmissionAccumulator::firstTaskId,
                        Comparator.nullsLast(Long::compareTo))
                .thenComparingInt(submission -> requireQaProcessSort(submission, activeOrderId))
                .thenComparing(PqcSubmissionAccumulator::qaProcessId,
                        Comparator.nullsLast(Long::compareTo)));
        int productMaxSort = 0;
        Map<Long, Integer> displaySortByQaProcessId = new LinkedHashMap<>();
        for (PqcSubmissionAccumulator submission : productProcesses) {
            int qaProcessSort = requireQaProcessSort(submission, activeOrderId);
            displaySortByQaProcessId.putIfAbsent(submission.qaProcessId(), qaProcessSort);
            productMaxSort = Math.max(productMaxSort, qaProcessSort);
        }
        int nextSort = productMaxSort;
        for (PqcSubmissionAccumulator submission : commonPackagingProcesses) {
            Integer displaySort = displaySortByQaProcessId.get(submission.qaProcessId());
            if (displaySort == null) {
                submission.setQaProcessDisplaySort(++nextSort);
                displaySortByQaProcessId.put(submission.qaProcessId(), submission.qaProcessDisplaySort);
            } else {
                submission.setQaProcessDisplaySort(displaySort);
            }
        }
        for (PqcSubmissionAccumulator submission : productProcesses) {
            Integer displaySort = displaySortByQaProcessId.get(submission.qaProcessId());
            if (displaySort == null) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
            }
            submission.setQaProcessDisplaySort(displaySort);
        }
        List<PqcSubmissionAccumulator> orderedProcesses = new ArrayList<>(
                productProcesses.size() + commonPackagingProcesses.size());
        orderedProcesses.addAll(productProcesses);
        orderedProcesses.addAll(commonPackagingProcesses);
        return orderedProcesses;
    }

    private static boolean isProductQaPqcSubmission(MesProcessPoolActiveOrderDO activeOrder,
                                                    MesPqcInspectionTaskDO task,
                                                    Long activeOrderId) {
        if (activeOrder == null || activeOrder.getQaRegulationVersionId() == null
                || task == null || task.getRegulationVersionId() == null) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        return Objects.equals(activeOrder.getQaRegulationVersionId(), task.currentRegulationVersionId())
                || (Boolean.TRUE.equals(task.getSuperseded()) && activeOrder.getQaRegulationId() != null
                    && Objects.equals(activeOrder.getQaRegulationId(), task.getQaRegulationId()));
    }

    private static int requireQaProcessSort(PqcSubmissionAccumulator submission, Long activeOrderId) {
        if (submission == null || submission.qaProcess == null || submission.qaProcess.getSort() == null) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        return submission.qaProcess.getSort();
    }

    private static boolean isStage1Simulation(MesProcessPoolActiveOrderDO activeOrder) {
        return activeOrder != null
                && Boolean.TRUE.equals(activeOrder.getSimulated())
                && "STAGE1".equals(activeOrder.getSimulationStage());
    }

    private Map<Long, MesTeamLeaderActiveOrderEventPartyReadDO> loadEventParties(
            Long activeOrderId, List<MesPqcInspectionTaskDO> tasks) {
        List<Long> eventIds = tasks.stream()
                .map(MesPqcInspectionTaskDO::getSubmittedEventId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (eventIds.isEmpty()) {
            return Map.of();
        }
        List<MesTeamLeaderActiveOrderEventPartyReadDO> parties =
                detailReadMapper.selectEventPartiesByEventIds(eventIds);
        Map<Long, MesTeamLeaderActiveOrderEventPartyReadDO> partiesById = mapById(parties,
                MesTeamLeaderActiveOrderEventPartyReadDO::getEventId, activeOrderId, "pqcEventParty");
        if (!partiesById.keySet().containsAll(eventIds)) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        for (MesTeamLeaderActiveOrderEventPartyReadDO party : partiesById.values()) {
            requireText(party.getSubmitterName(), activeOrderId);
        }
        return partiesById;
    }

    private Map<Long, PqcSubmittedSnapshot> loadPqcSubmittedItemsByEventId(
            Long activeOrderId, List<MesPqcInspectionTaskDO> tasks,
            Map<Long, List<MesPqcResubmissionEvidence.Resubmission>> resubmissions) {
        List<Long> eventIds = tasks.stream()
                .map(MesPqcInspectionTaskDO::getSubmittedEventId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (eventIds.isEmpty()) {
            return Map.of();
        }
        List<MesProProcessPoolEventDO> events = eventMapper.selectBatchIds(eventIds);
        Map<Long, MesProProcessPoolEventDO> eventsById = mapById(events,
                MesProProcessPoolEventDO::getId, activeOrderId, "pqcEvent");
        if (!eventsById.keySet().containsAll(eventIds)) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        var revisions = eventRevisionMapper.selectList(new cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX<MesProProcessPoolEventRevisionDO>()
                .in(MesProProcessPoolEventRevisionDO::getEventId, eventIds)
                .eq(MesProProcessPoolEventRevisionDO::getRevisionStatus, MesProProcessPoolEventRevisionDO.STATUS_EFFECTIVE));
        var revisionsByEvent = revisions.stream().collect(Collectors.groupingBy(MesProProcessPoolEventRevisionDO::getEventId));
        var reviewsByEvent = revisions.isEmpty() ? Map.<Long, List<cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO>>of()
                : businessReviewMapper.selectFormalReviewsByEventIds(
                        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId(), revisionsByEvent.keySet())
                        .stream().collect(Collectors.groupingBy(cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO::getEventId));
        Map<Long, PqcSubmittedSnapshot> itemsByEventId =
                new LinkedHashMap<>();
        for (Long eventId : eventIds) {
            MesProProcessPoolEventDO event = eventsById.get(eventId);
            if (event == null
                    || !MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION.equals(event.getEventType())) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
            }
            var eventRevisions = revisionsByEvent.getOrDefault(eventId, List.of());
            itemsByEventId.put(eventId, resolvePqcOriginalSubmittedItems(event, activeOrderId, eventRevisions));
            if (!eventRevisions.isEmpty()) {
                resubmissions.put(eventId, MesPqcResubmissionEvidence.read(event, activeOrderId, eventRevisions,
                        reviewsByEvent.getOrDefault(eventId, List.of()),
                        revision -> correctionSignatureEvidenceReader.read(event, revision)));
            }
        }
        return itemsByEventId;
    }

    private record PqcSubmittedSnapshot(int inspectionQuantity, int scrapQuantity,
                                        List<MesTeamLeaderActiveOrderDetail.PqcSubmissionItemDetail> items) {
    }

    private PqcSubmittedSnapshot resolvePqcOriginalSubmittedItems(
            MesProProcessPoolEventDO event, Long activeOrderId, List<MesProProcessPoolEventRevisionDO> revisions) {
        String payloadJson = resolvePqcOriginalSubmittedPayloadJson(event, activeOrderId, revisions);
        Map<?, ?> payload = parseOriginalPayload(payloadJson, activeOrderId);
        if (payload == null) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        Object rootPayload = payload.get("rawPayload");
        if (rootPayload instanceof Map<?, ?> rawPayload) {
            payload = rawPayload;
        }
        int inspectionQuantity = requirePqcSnapshotQuantity(payload, "actualInspectionQuantity", 1);
        int scrapQuantity = requirePqcSnapshotQuantity(payload, "scrapQuantity", 0);
        if (scrapQuantity > inspectionQuantity) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "originalPqcPayload.scrapQuantity");
        }
        Object pqcItemDetails = payload.get("pqcItemDetails");
        if (pqcItemDetails != null) {
            return new PqcSubmittedSnapshot(inspectionQuantity, scrapQuantity,
                    resolvePqcSubmittedItemDetails(pqcItemDetails, activeOrderId));
        }
        Object itemResults = payload.get("itemResults");
        if (itemResults != null) {
            return new PqcSubmittedSnapshot(inspectionQuantity, scrapQuantity,
                    resolvePqcSubmittedItemDetails(itemResults, activeOrderId));
        }
        throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
    }

    private static int requirePqcSnapshotQuantity(Map<?, ?> payload, String field, int minimum) {
        try {
            String value = trimToNull(payload.get(field));
            if (value == null) {
                throw new IllegalArgumentException("missing quantity");
            }
            int quantity = new BigDecimal(value).intValueExact();
            if (quantity < minimum) {
                throw new IllegalArgumentException("invalid quantity");
            }
            return quantity;
        } catch (IllegalArgumentException | ArithmeticException ex) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "originalPqcPayload." + field);
        }
    }

    private String resolvePqcOriginalSubmittedPayloadJson(MesProProcessPoolEventDO event, Long activeOrderId,
            List<MesProProcessPoolEventRevisionDO> revisions) {
        MesProProcessPoolEventRevisionDO firstRevision = revisions == null ? null : revisions.stream()
                .filter(Objects::nonNull)
                .filter(revision -> MesProProcessPoolEventRevisionDO.STATUS_EFFECTIVE.equals(
                        revision.getRevisionStatus()))
                .min(Comparator
                        .comparing(MesProProcessPoolEventRevisionDO::getServerRevisionTime,
                                Comparator.nullsLast(LocalDateTime::compareTo))
                        .thenComparing(MesProProcessPoolEventRevisionDO::getId,
                                Comparator.nullsLast(Long::compareTo)))
                .orElse(null);
        String payloadJson = firstRevision == null ? event.getRawPayload() : firstRevision.getBeforePayload();
        if (trimToNull(payloadJson) == null) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        return payloadJson;
    }

    private static List<MesTeamLeaderActiveOrderDetail.PqcSubmissionItemDetail> resolvePqcSubmittedItemDetails(
            Object value, Long activeOrderId) {
        if (!(value instanceof List<?> sourceItems) || sourceItems.isEmpty()) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        List<MesTeamLeaderActiveOrderDetail.PqcSubmissionItemDetail> rows = new ArrayList<>();
        for (Object sourceItem : sourceItems) {
            if (!(sourceItem instanceof Map<?, ?> item)) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
            }
            String itemCode = requireStringValue(item.get("itemCode"), activeOrderId);
            String itemName = stringValue(item.get("itemName"));
            String inspectionMethod = stringValue(item.get("inspectionMethod"));
            String standardText = stringValue(item.get("standardText"));
            String judgement = requireStringValue(item.get("judgement"), activeOrderId);
            String itemResult = stringValue(item.get("itemResult"));
            String selectedEquipmentName = stringValue(item.get("selectedEquipmentName"));
            String selectedEquipmentNumber = stringValue(item.get("selectedEquipmentNumber"));
            List<String> sampleValues = resolvePqcSubmittedSampleValues(item, activeOrderId);
            for (int index = 0; index < sampleValues.size(); index++) {
                String measuredValue = sampleValues.get(index);
                rows.add(new MesTeamLeaderActiveOrderDetail.PqcSubmissionItemDetail()
                        .setSampleNo(index + 1)
                        .setItemCode(itemCode)
                        .setItemName(itemName)
                        .setInspectionMethod(inspectionMethod)
                        .setStandardText(standardText)
                        .setMeasuredValue(measuredValue)
                        .setItemResult(itemResult)
                        .setJudgement(resolvePqcSubmittedSampleJudgement(item, sampleValues.get(0),
                                measuredValue, judgement))
                        .setSelectedEquipmentName(selectedEquipmentName)
                        .setSelectedEquipmentNumber(selectedEquipmentNumber));
            }
        }
        if (rows.isEmpty()) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        return List.copyOf(rows);
    }

    private static String resolvePqcSubmittedSampleJudgement(Map<?, ?> item, String firstValue,
                                                            String measuredValue, String firstJudgement) {
        // The snapshot judgement belongs to the first value, not to every value in the item.
        if (Objects.equals(firstValue, measuredValue)) {
            return firstJudgement;
        }
        try {
            String resultType = trimToNull(item.get("resultType"));
            if (resultType == null) {
                throw new IllegalArgumentException("resultType is required");
            }
            BigDecimal lower = item.get("standardLowerLimit") == null ? null
                    : new BigDecimal(item.get("standardLowerLimit").toString());
            BigDecimal upper = item.get("standardUpperLimit") == null ? null
                    : new BigDecimal(item.get("standardUpperLimit").toString());
            Integer precision = item.get("standardPrecision") == null ? null
                    : new BigDecimal(item.get("standardPrecision").toString()).intValueExact();
            return PqcResultValueValidator.validate(resultType, measuredValue, lower, upper, precision).judgement();
        } catch (IllegalArgumentException | ArithmeticException ex) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED,
                    "originalPqcPayload.pqcItemDetails." + item.get("itemCode") + ": " + ex.getMessage());
        }
    }

    private static List<String> resolvePqcSubmittedSampleValues(Map<?, ?> item, Long activeOrderId) {
        Object sampleValues = item.get("sampleValues");
        if (sampleValues instanceof List<?> values) {
            List<String> normalizedValues = values.stream()
                    .map(MesTeamLeaderActiveOrderDetailServiceImpl::trimToNull)
                    .filter(Objects::nonNull)
                    .toList();
            if (normalizedValues.isEmpty()) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
            }
            return normalizedValues;
        }
        String measuredValue = firstNonBlankString(item.get("measuredValue"), item.get("itemResult"));
        if (measuredValue == null) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        return List.of(measuredValue);
    }

    private static MesTeamLeaderActiveOrderDetail.InputMaterialDetail toInputMaterialDetail(
            MesFrontlineProcessMaterial material) {
        return new MesTeamLeaderActiveOrderDetail.InputMaterialDetail()
                .setMaterialId(material.materialId())
                .setMaterialCode(material.materialCode())
                .setMaterialName(material.materialName())
                .setBalanceClass(material.balanceClass())
                .setBalanceUnit(material.inputUnitName())
                .setBomQuantity(material.bomQuantity())
                .setMaterialSpecification(material.materialSpecification())
                .setBatchCodes(List.copyOf(material.batchCodes()))
                .setRequestedQuantity(material.requestedQuantity())
                .setActualQuantity(material.actualQuantity())
                .setBaseActualQuantity(material.baseActualQuantity())
                .setSourcePickListIds(List.copyOf(material.sourcePickListIds()))
                .setSourcePickListNos(List.copyOf(material.sourcePickListNos()))
                .setSourcePickListItemIds(List.copyOf(material.sourcePickListItemIds()))
                .setSourceSnapshotHash(material.sourceSnapshotHash());
    }

    private static MesTeamLeaderActiveOrderDetail.PqcSubmissionItemDetail toPqcSubmissionItemDetail(
            MesPqcProcessInspectionAggregateDetailDO detail) {
        return new MesTeamLeaderActiveOrderDetail.PqcSubmissionItemDetail()
                .setAggregateDetailId(detail.getId())
                .setSampleNo(detail.getSampleNo())
                .setItemCode(detail.getItemCode())
                .setItemName(detail.getItemName())
                .setInspectionMethod(detail.getInspectionMethod())
                .setStandardText(detail.getStandardText())
                .setMeasuredValue(detail.getMeasuredValue())
                .setItemResult(detail.getItemResult())
                .setJudgement(detail.getJudgement())
                .setSelectedEquipmentId(detail.getSelectedEquipmentId())
                .setSelectedEquipmentCode(detail.getSelectedEquipmentCode())
                .setSelectedEquipmentName(detail.getSelectedEquipmentName())
                .setSelectedEquipmentNumber(detail.getSelectedEquipmentNumber());
    }

    private static void validateProcessRow(MesTeamLeaderActiveOrderDetailReadDO row, Long activeOrderId) {
        if (row == null || row.getSnapshotId() == null || row.getRouteProcessId() == null || row.getProcessId() == null
                || requiredQuantityOf(row) == null || requiredQuantityOf(row).compareTo(BigDecimal.ZERO) <= 0) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        requireText(row.getProcessName(), activeOrderId);
    }

    private static BigDecimal requiredQuantityOf(MesTeamLeaderActiveOrderDetailReadDO row) {
        return READ_ROW_REQUIRED_QUANTITY.apply(row);
    }

    private static BigDecimal requiredQuantityOf(MesTeamLeaderActiveOrderDetail.ProcessDetail process) {
        return READ_DETAIL_REQUIRED_QUANTITY.apply(process);
    }

    private static void requireText(String value, Long activeOrderId) {
        if (value == null || value.isBlank()) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
    }

    private static String requireTextValue(String value, Long activeOrderId) {
        requireText(value, activeOrderId);
        return value;
    }

    private static <T> List<Long> distinctIds(List<T> rows, Function<T, Long> idGetter) {
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        return rows.stream()
                .filter(Objects::nonNull)
                .map(idGetter)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    private static <T> Map<Long, T> mapById(List<T> rows, Function<T, Long> idGetter,
                                             Long activeOrderId, String sourceName) {
        if (rows == null) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        try {
            return rows.stream().collect(Collectors.toMap(idGetter, Function.identity(),
                    (left, right) -> {
                        throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
                    }, LinkedHashMap::new));
        } catch (NullPointerException exception) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
    }

    private record ProcessIdentity(Long routeProcessId, Long processId) {
    }

    private record FormalInputSourceSnapshot(Long activeOrderId, JSONObject sources, String sourceSnapshotHash) {
    }

    private record PqcSubmissionIdentity(ProcessIdentity processIdentity, Long qaProcessId, String qaItemCode,
                                         String inspectionRuleKey, LocalDate businessDate, String shiftCode,
                                         Integer roundNo, Long submittedEventId, Long productionEventId) {
    }

    private record PqcStage1SubmissionDisplayIdentity(Long regulationVersionId, Long qaProcessId, String qaItemCode,
                                                      String inspectionRuleKey, String inspectionType,
                                                      LocalDate businessDate, String shiftCode, Integer roundNo) {

        private static PqcStage1SubmissionDisplayIdentity of(MesPqcInspectionTaskDO task) {
            return new PqcStage1SubmissionDisplayIdentity(task.getRegulationVersionId(), task.getQaProcessId(),
                    trimToNull(task.getQaItemCode()), trimToNull(task.getInspectionRuleKey()),
                    normalizePqcInspectionType(task.getInspectionType()), task.getBusinessDate(),
                    trimToNull(task.getShiftCode()), task.getRoundNo());
        }
    }

    private static final class SupplementAccumulator {
        private final MesMdItemDO material;
        private final String materialCode;
        private final String materialName;
        private final String materialSpecification;
        private final LinkedHashSet<String> batchCodes = new LinkedHashSet<>();
        private final LinkedHashSet<Long> replenishmentListIds = new LinkedHashSet<>();
        private final LinkedHashSet<String> replenishmentListNos = new LinkedHashSet<>();
        private final LinkedHashSet<Long> replenishmentListItemIds = new LinkedHashSet<>();
        private BigDecimal requestedQuantity = BigDecimal.ZERO;
        private BigDecimal actualQuantity = BigDecimal.ZERO;
        private BigDecimal baseActualQuantity = BigDecimal.ZERO;

        private SupplementAccumulator(MesMdItemDO material, ErpKingdeeProductionReplenishmentListItemDO firstItem) {
            this.material = material;
            this.materialCode = trimToNull(firstItem.getMaterialNumber());
            this.materialName = trimToNull(firstItem.getMaterialName());
            this.materialSpecification = trimToNull(firstItem.getMaterialSpecification());
        }

        private void add(ErpKingdeeProductionReplenishmentListItemDO item,
                         ErpKingdeeProductionReplenishmentListDO header) {
            batchCodes.add(trimToNull(item.getLotNumber()));
            replenishmentListIds.add(item.getProductionReplenishmentListId());
            replenishmentListNos.add(trimToNull(header.getSourceBillNo()));
            replenishmentListItemIds.add(item.getId());
            requestedQuantity = requestedQuantity.add(zeroIfNull(item.getRequestedQuantity()));
            actualQuantity = actualQuantity.add(zeroIfNull(item.getActualQuantity()));
            baseActualQuantity = baseActualQuantity.add(zeroIfNull(item.getBaseActualQuantity()));
        }

        private MesTeamLeaderActiveOrderDetail.SupplementMaterialDetail toDetail() {
            return new MesTeamLeaderActiveOrderDetail.SupplementMaterialDetail()
                    .setMaterialId(material == null ? null : material.getId())
                    .setMaterialCode(materialCode)
                    .setMaterialName(materialName)
                    .setMaterialSpecification(materialSpecification)
                    .setBatchCodes(batchCodes.stream().filter(Objects::nonNull).sorted().toList())
                    .setRequestedQuantity(requestedQuantity)
                    .setActualQuantity(actualQuantity)
                    .setBaseActualQuantity(baseActualQuantity)
                    .setSourceReplenishmentListIds(replenishmentListIds.stream().sorted().toList())
                    .setSourceReplenishmentListNos(replenishmentListNos.stream().filter(Objects::nonNull).sorted().toList())
                    .setSourceReplenishmentListItemIds(replenishmentListItemIds.stream().sorted().toList());
        }

        private static BigDecimal zeroIfNull(BigDecimal value) {
            return value == null ? BigDecimal.ZERO : value;
        }
    }

    private static final class PickListIssue {
        private final String billNo;
        private String explicitUnit;
        private final Set<Long> itemIds = new java.util.TreeSet<>();
        private final Set<String> batches = new java.util.TreeSet<>();
        private BigDecimal actualQuantity = BigDecimal.ZERO;

        private PickListIssue(String billNo) {
            this.billNo = billNo;
        }
    }

    private static final class InputMaterialUsageAccumulator {
        private final String materialCode;
        private final Map<Long, PickListIssue> issuesByDocument = new LinkedHashMap<>();
        private String materialName;
        private String materialSpecification;
        private String sourceSnapshotHash;
        private boolean missingUnit;
        private final LinkedHashSet<String> batchCodes = new LinkedHashSet<>();
        private final LinkedHashSet<Long> pickListIds = new LinkedHashSet<>();
        private final LinkedHashSet<String> pickListNos = new LinkedHashSet<>();
        private final LinkedHashSet<Long> pickListItemIds = new LinkedHashSet<>();
        private BigDecimal requestedQuantity = BigDecimal.ZERO;
        private BigDecimal actualQuantity = BigDecimal.ZERO;
        private BigDecimal baseActualQuantity = BigDecimal.ZERO;

        private InputMaterialUsageAccumulator(String materialCode) {
            this.materialCode = materialCode;
        }

        private void add(Long activeOrderId, JSONObject header, Long pickListItemId, JSONObject item,
                         String sourceSnapshotHash, boolean mapped) {
            String lotNumber = trimToNull(item.getString("lotNumber"));
            String sourceBillNo = trimToNull(header.getString("sourceBillNo"));
            Long pickListId = header.getLong("pickListId");
            BigDecimal actualQuantity = item.getBigDecimal("actualQuantity");
            if ((!mapped && lotNumber == null) || sourceBillNo == null || pickListId == null || actualQuantity == null) {
                throw invalidCompletedInput(activeOrderId, "订单级输入物料来源缺少批号、来源身份或实发数量：" + materialCode);
            }
            // Actual issues sum distinct frozen lines within one bill. The material-list usage
            // below is a separate maximum; it is not an issue quantity for any bill.
            var issue = issuesByDocument.computeIfAbsent(pickListId, ignored -> new PickListIssue(sourceBillNo));
            if (!issue.billNo.equals(sourceBillNo)) {
                throw invalidCompletedInput(activeOrderId, "同一领料单来源单号不一致：" + pickListId);
            }
            String unit = trimToNull(item.getString("unitName"));
            missingUnit |= unit == null;
            if (unit != null) {
                if (issue.explicitUnit != null && !issue.explicitUnit.equals(unit)) {
                    throw invalidCompletedInput(activeOrderId, "同单同物料实发计量单位冲突：" + sourceBillNo + "/"
                            + materialCode + "，" + issue.explicitUnit + " 与 " + unit + "，领料明细 ID " + pickListItemId);
                }
                issue.explicitUnit = unit;
            }
            issue.itemIds.add(pickListItemId);
            if (lotNumber != null) issue.batches.add(lotNumber);
            issue.actualQuantity = issue.actualQuantity.add(actualQuantity);
            pickListItemIds.add(pickListItemId);
            if (lotNumber != null) batchCodes.add(lotNumber);
            pickListIds.add(pickListId);
            pickListNos.add(sourceBillNo);
            if (materialName == null) {
                materialName = trimToNull(item.getString("materialName"));
            }
            if (materialSpecification == null) {
                materialSpecification = trimToNull(item.getString("materialSpecification"));
            }
            if (this.sourceSnapshotHash == null) {
                this.sourceSnapshotHash = sourceSnapshotHash;
            } else if (!Objects.equals(this.sourceSnapshotHash, sourceSnapshotHash)) {
                throw invalidCompletedInput(activeOrderId, "订单级输入物料来源快照不一致：" + materialCode);
            }
            BigDecimal itemRequestedQuantity = zeroIfNull(item.getBigDecimal("requestedQuantity"));
            BigDecimal itemBaseActualQuantity = zeroIfNull(item.getBigDecimal("baseActualQuantity"));
            if (actualQuantity.compareTo(this.actualQuantity) > 0) {
                requestedQuantity = itemRequestedQuantity;
                this.actualQuantity = actualQuantity;
                baseActualQuantity = itemBaseActualQuantity;
            }
        }

        private MesTeamLeaderActiveOrderDetail.InputMaterialDetail toDetail() {
            var units = issuesByDocument.values().stream().map(issue -> issue.explicitUnit)
                    .filter(Objects::nonNull).distinct().toList();
            return new MesTeamLeaderActiveOrderDetail.InputMaterialDetail()
                    .setMaterialCode(materialCode)
                    .setUnitName(!missingUnit && units.size() == 1 ? units.get(0) : null)
                    .setUnitConflict(units.size() > 1)
                    .setMaterialName(materialName)
                    .setMaterialSpecification(materialSpecification)
                    .setBatchCodes(batchCodes.stream().filter(Objects::nonNull).sorted().toList())
                    .setRequestedQuantity(requestedQuantity)
                    .setActualQuantity(actualQuantity)
                    .setBaseActualQuantity(baseActualQuantity)
                    .setSourcePickListIds(pickListIds.stream().sorted().toList())
                    .setSourcePickListNos(pickListNos.stream().filter(Objects::nonNull).sorted().toList())
                    .setSourcePickListItemIds(pickListItemIds.stream().sorted().toList())
                    .setSourceSnapshotHash(sourceSnapshotHash);
        }

        private static BigDecimal zeroIfNull(BigDecimal value) {
            return value == null ? BigDecimal.ZERO : value;
        }
    }

    private final class PqcSubmissionAccumulator {
        private final MesPqcInspectionTaskDO firstTask;
        private final MesQaInspectionRegulationProcessDO qaProcess;
        private final boolean productQaSource;
        private final String qaProcessDisplayName;
        private final LinkedHashSet<Long> pqcTaskIds = new LinkedHashSet<>();
        private final LinkedHashSet<Long> submittedEventIds = new LinkedHashSet<>();
        private final Map<Long, String> originalBusinessIdentities = new LinkedHashMap<>();
        private final LinkedHashSet<Long> productionEventIds = new LinkedHashSet<>();
        private final LinkedHashSet<String> submitterNames = new LinkedHashSet<>();
        private final LinkedHashSet<String> reviewerNames = new LinkedHashSet<>();
        private final List<MesTeamLeaderActiveOrderDetail.SignatureDetail> submitterSignatures = new ArrayList<>();
        private final List<MesTeamLeaderActiveOrderDetail.SignatureDetail> reviewerSignatures = new ArrayList<>();
        private final List<MesTeamLeaderActiveOrderDetail.PqcSubmissionItemDetail> submittedItems = new ArrayList<>();
        private final List<MesTeamLeaderActiveOrderDetail.PqcSubmissionItemDetail> processInspectionItems =
                new ArrayList<>();
        private Integer actualInspectionQuantity;
        private Integer scrapQuantity;
        private Integer submittedInspectionQuantity;
        private Integer submittedScrapQuantity;
        private Integer qaProcessDisplaySort;

        private PqcSubmissionAccumulator(MesPqcInspectionTaskDO firstTask,
                                         MesQaInspectionRegulationProcessDO qaProcess,
                                         boolean productQaSource) {
            this.firstTask = firstTask;
            this.qaProcess = qaProcess;
            this.productQaSource = productQaSource;
            this.qaProcessDisplayName = productQaSource ? qaProcess.getProcessName()
                    : QaProcessDisplayName.forCommonRegulation(qaProcess.getProcessName());
        }

        private void add(MesPqcInspectionTaskDO task, List<MesPqcProcessInspectionAggregateDetailDO> details,
                         PqcSubmittedSnapshot submittedSnapshot,
                         MesTeamLeaderActiveOrderEventPartyReadDO eventParty, Long activeOrderId,
                         List<MesPqcResubmissionEvidence.Resubmission> resubmissions) {
            pqcTaskIds.add(task.getId());
            if (task.getSubmittedEventId() != null) {
                if (submittedSnapshot == null || submittedSnapshot.items().isEmpty()) {
                    throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
                }
                submittedSnapshot.items().forEach(item -> item.setPqcTaskId(task.getId()).setSubmittedEventId(task.getSubmittedEventId()));
                this.submittedItems.addAll(submittedSnapshot.items());
                submittedInspectionQuantity = submittedSnapshot.inspectionQuantity();
                submittedScrapQuantity = submittedSnapshot.scrapQuantity();
                if (eventParty == null) {
                    throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
                }
                // One event can cover several inspection items. Simulation details have no formal signature ID.
                if (submittedEventIds.add(task.getSubmittedEventId())) {
                    originalBusinessIdentities.put(task.getSubmittedEventId(),
                            new MesSubmissionBusinessIdentityReader(eventMapper, businessReviewMapper)
                                    .read(task.getSubmittedEventId(), eventParty.getReviewerSignatureId()));
                    submitterNames.add(trimToNull(eventParty.getSubmitterName()));
                    reviewerNames.add(trimToNull(eventParty.getReviewerName()));
                    if (eventParty.getSubmitterSignatureId() != null) {
                        submitterSignatures.add(submissionSignatureIdentityReader.read(eventParty.getSubmitterSignatureId(),
                                task.getSubmittedEventId(), activeOrderId, "PQC_SUBMIT"));
                    }
                    resubmissions.forEach(row -> {
                        submitterSignatures.add(row.signature());
                        String inspection = switch (task.getInspectionType()) {
                            case "FIRST" -> "首检";
                            case "PATROL" -> "第" + task.getRoundNo() + "轮巡检";
                            case "FINAL" -> "末检";
                            default -> throw new IllegalStateException("检验重提的检验类型无效");
                        };
                        row.operation().setOperationName("重新提交过程检验记录：" + qaProcessDisplayName + "（" + inspection + "）");
                    });
                    var review = toReviewSignature(eventParty.getReviewerSignatureId(), eventParty.getReviewerName(),
                            eventParty.getReviewerSignedAt(), eventParty.getReviewerBusinessOccurredAt(),
                            eventParty.getReviewerSimulated());
                    if (review != null) {
                        reviewerSignatures.add(review);
                    }
                }
                scrapQuantity = addScrapQuantity(scrapQuantity, eventParty.getScrapQuantity());
                if (eventParty.getProductionEventId() != null) {
                    productionEventIds.add(eventParty.getProductionEventId());
                }
            }
            if (actualInspectionQuantity == null
                    || (task.getActualInspectionQuantity() != null
                    && task.getActualInspectionQuantity() > actualInspectionQuantity)) {
                actualInspectionQuantity = task.getActualInspectionQuantity();
            }
            details.stream()
                    .sorted(Comparator
                            .comparing(MesPqcProcessInspectionAggregateDetailDO::getSampleNo,
                                    Comparator.nullsLast(Integer::compareTo))
                            .thenComparing(MesPqcProcessInspectionAggregateDetailDO::getItemCode,
                                    Comparator.nullsLast(String::compareTo))
                            .thenComparing(MesPqcProcessInspectionAggregateDetailDO::getId,
                                    Comparator.nullsLast(Long::compareTo)))
                    .map(MesTeamLeaderActiveOrderDetailServiceImpl::toPqcSubmissionItemDetail)
                    .forEach(processInspectionItems::add);
        }

        private MesTeamLeaderActiveOrderDetail.PqcSubmissionDetail toDetail(
                Map<Long, MesTeamLeaderActiveOrderDetail.SignatureDetail> productionSignaturesByEventId) {
            List<Long> taskIds = List.copyOf(pqcTaskIds);
            List<Long> eventIds = List.copyOf(submittedEventIds);
            List<Long> productionIds = List.copyOf(productionEventIds);
            List<MesTeamLeaderActiveOrderDetail.SignatureDetail> productionSignatures = productionEventIds.stream()
                    .map(productionSignaturesByEventId::get)
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();
            return new MesTeamLeaderActiveOrderDetail.PqcSubmissionDetail()
                    .setPqcTaskId(taskIds.isEmpty() ? null : taskIds.get(0))
                    .setRegulationVersionId(firstTask.getRegulationVersionId())
                    .setPqcTaskIds(taskIds)
                    .setSubmittedEventId(eventIds.isEmpty() ? null : eventIds.get(0))
                    .setSubmittedEventIds(eventIds)
                    .setOriginalBusinessIdentities(eventIds.stream().map(originalBusinessIdentities::get).toList())
                    .setProductionEventId(productionIds.isEmpty() ? null : productionIds.get(0))
                    .setProductionEventIds(productionIds)
                    .setProductionSubmitterSignatures(productionSignatures)
                    .setQaProcessId(qaProcess.getId())
                    .setQaProcessCode(qaProcess.getProcessCode())
                    .setQaProcessName(qaProcessDisplayName)
                    .setQaProcessSort(qaProcessDisplaySort)
                    .setQaItemCode(firstTask.getQaItemCode())
                    .setInspectionRuleKey(firstTask.getInspectionRuleKey())
                    .setInspectionType(firstTask.getInspectionType())
                    .setBusinessDate(firstTask.getBusinessDate())
                    .setShiftCode(firstTask.getShiftCode())
                    .setRoundNo(firstTask.getRoundNo())
                    .setInspectionGroupNo(firstTask.getInspectionGroupNo())
                    .setReviewStatuses(originalBusinessIdentities.values().stream().map(identity -> {
                        String status = JSON.parseObject(identity).getString("reviewStatus");
                        return status == null ? "PENDING" : status;
                    }).toList())
                    .setActualInspectionQuantity(actualInspectionQuantity)
                    .setScrapQuantity(scrapQuantity)
                    .setSubmittedInspectionQuantity(submittedInspectionQuantity)
                    .setSubmittedScrapQuantity(submittedScrapQuantity)
                    .setTaskStatus(firstTask.getTaskStatus())
                    .setSubmitterName(joinDistinctTexts(submitterNames))
                    .setReviewerName(joinDistinctTexts(reviewerNames))
                    .setSubmitterSignatures(List.copyOf(submitterSignatures))
                    .setReviewerSignatures(List.copyOf(reviewerSignatures))
                    .setSubmittedItems(List.copyOf(submittedItems))
                    .setProcessInspectionItems(List.copyOf(processInspectionItems));
        }

        private Long firstTaskId() {
            return firstTask.getId();
        }

        private Long qaProcessId() {
            return qaProcess.getId();
        }

        private ProcessIdentity processIdentity() {
            return new ProcessIdentity(firstTask.getRouteProcessId(), firstTask.getProcessId());
        }

        private void setQaProcessDisplaySort(Integer qaProcessDisplaySort) {
            this.qaProcessDisplaySort = qaProcessDisplaySort;
        }
    }

    private static Integer addScrapQuantity(Integer current, Integer next) {
        if (next == null) {
            return current;
        }
        return (current == null ? 0 : current) + next;
    }

    private static MesTeamLeaderActiveOrderDetail.SignatureDetail toReviewSignature(
            Long signatureId, String signerName, LocalDateTime signedAt, LocalDateTime businessOccurredAt,
            Boolean simulated) {
        if (signatureId == null) {
            return null;
        }
        if (Boolean.TRUE.equals(simulated)) {
            return MesSubmissionSignatureIdentityReader.simulationDetail(signerName, signedAt);
        }
        return new MesTeamLeaderActiveOrderDetail.SignatureDetail()
                .setSignatureId(signatureId)
                .setSignerName(trimToNull(signerName))
                .setSignedAt(signedAt)
                .setBusinessOccurredAt(businessOccurredAt)
                .setRole("FORM_REVIEW");
    }

    private static String joinDistinctTexts(Set<String> values) {
        String joined = values.stream()
                .map(MesTeamLeaderActiveOrderDetailServiceImpl::trimToNull)
                .filter(Objects::nonNull)
                .collect(Collectors.joining("、"));
        return joined.isBlank() ? null : joined;
    }

    private void attachInternalSubmissions(MesProcessPoolActiveOrderDO order,
                                           Map<ProcessIdentity, ProcessAccumulator> processes) {
        var events = eventMapper.selectInternalSubmissions(order.getId(), order.getWorkOrderId(), order.getRouteId());
        if (events.isEmpty()) return;
        var approved = internalReview.approved(events, false);
        var submissions = new LinkedHashMap<ProcessIdentity, List<MesTeamLeaderActiveOrderDetail.InternalSubmission>>();
        for (var event : events) {
            var key = new ProcessIdentity(event.getRouteProcessId(), event.getProcessId());
            if (!processes.containsKey(key)) {
                throw new IllegalStateException("内部工序报工记录不完整，事件 " + event.getId());
            }
            var signature = submissionSignatureIdentityReader.readInternalSource(event, order.getId());
            submissions.computeIfAbsent(key, ignored -> new ArrayList<>()).add(
                    MesTeamLeaderActiveOrderDetail.InternalSubmission.from(event, signature, approved.get(event.getId())));
        }
        submissions.forEach((key, rows) -> processes.get(key).process.setInternalSubmissions(rows));
    }

    private final class ProcessAccumulator {
        private final MesTeamLeaderActiveOrderDetail.ProcessDetail process;
        private final List<MesTeamLeaderActiveOrderDetail.SubmissionDetail> submissions = new ArrayList<>();
        private final List<MesTeamLeaderActiveOrderDetail.PqcSubmissionDetail> pqcSubmissions = new ArrayList<>();
        private List<MesTeamLeaderActiveOrderDetail.InputMaterialDetail> inputMaterials = List.of();
        private List<MesTeamLeaderActiveOrderDetail.SupplementMaterialDetail> supplementMaterials = List.of();
        private BigDecimal submittedQuantity = BigDecimal.ZERO;

        private ProcessAccumulator(MesTeamLeaderActiveOrderDetailReadDO row) {
            this.process = new MesTeamLeaderActiveOrderDetail.ProcessDetail()
                    .setRouteProcessId(row.getRouteProcessId())
                    .setProcessId(row.getProcessId())
                    .setProcessCode(row.getProcessCode())
                    .setProcessName(row.getProcessName())
                    .setKeyFlag(Boolean.TRUE.equals(row.getKeyFlag()))
                    .setRequiredQuantity(requiredQuantityOf(row));
        }

        private void addSubmission(MesTeamLeaderActiveOrderDetailReadDO row, Long activeOrderId) {
            if (row.getEventId() == null) {
                return;
            }
            var submission = addProductionRecord(row, activeOrderId);
            submission
                    .setOriginalBusinessIdentityJson(new MesSubmissionBusinessIdentityReader(eventMapper, businessReviewMapper).read(row.getEventId(), row.getReviewerSignatureId()))
                    .setSubmitterSignature(submissionSignatureIdentityReader.read(row.getSubmitterSignatureId(),
                            row.getEventId(), activeOrderId, "PRODUCTION_SUBMIT"))
                    .setReviewerSignature(toReviewSignature(row.getReviewerSignatureId(),
                            row.getReviewerName(), row.getReviewerSignedAt(), row.getReviewerBusinessOccurredAt(),
                            row.getReviewerSimulated()));
        }

        // PQC needs the production facts, without signature evidence or business identity snapshots.
        private MesTeamLeaderActiveOrderDetail.SubmissionDetail addProductionRecord(
                MesTeamLeaderActiveOrderDetailReadDO row, Long activeOrderId) {
            if (row.getSubmittedQuantity() == null || row.getSubmittedQuantity().signum() < 0) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
            }
            requireText(row.getSubmitterName(), activeOrderId);
            if (row.getSubmittedAt() == null) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
            }
            Map<?, ?> originalPayload = parseOriginalPayload(row.getOriginalPayloadJson(), activeOrderId);
            if (originalPayload == null || originalPayload.get("outputQuantity") == null
                    || originalPayload.get("lossQuantity") == null) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
            }
            BigDecimal output = bigDecimalValue(originalPayload.get("outputQuantity"), activeOrderId);
            BigDecimal loss = bigDecimalValue(originalPayload.get("lossQuantity"), activeOrderId);
            boolean lossOnly = MesProcessPoolReportAllocationDO.MODE_FRONTLINE_LOSS.equals(row.getAllocationMode());
            if (lossOnly != (row.getSubmittedQuantity().signum() == 0)) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
            }
            if (lossOnly) {
                // 报损关联只在签名所属原单、原工序计入明细，不贡献产量。
                if (row.getSubmitterSignatureId() == null || row.getSubmitterSignatureId() <= 0
                        || output.signum() != 0 || loss.signum() <= 0
                        || !Boolean.TRUE.equals(originalPayload.get("hasActualLoss"))
                        || !sameSignedId(originalPayload.get("activeOrderId"), activeOrderId)
                        || !(originalPayload.get("activeOrderProcess") instanceof Map<?, ?> source)
                        || !sameSignedId(source.get("activeOrderId"), activeOrderId)
                        || !sameSignedId(source.get("activeOrderProcessSnapshotId"), row.getSnapshotId())
                        || !sameSignedId(source.get("routeProcessId"), row.getRouteProcessId())
                        || !sameSignedId(source.get("processId"), row.getProcessId())) {
                    throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
                }
            }
            var inputLosses = originalPayload.get("inputLosses");
            var inputLossReasons = originalPayload.get("inputLossReasons");
            var submission = new MesTeamLeaderActiveOrderDetail.SubmissionDetail()
                    .setInputLossReasons(inputLossReasons == null ? List.of() : JsonUtils.parseArray(
                            JsonUtils.toJsonString(inputLossReasons),
                            cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.InputMaterialLoss.Reason.class))
                    .setInputLosses(inputLosses == null ? List.of() :
                            JsonUtils.parseArray(
                                    JsonUtils.toJsonString(inputLosses),
                                    cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.InputMaterialLoss.class))
                    .setEventId(row.getEventId())
                    .setSubmittedQuantity(row.getSubmittedQuantity())
                    .setReviewStatus(row.getReviewStatus())
                    .setOriginalOutputQuantity(output)
                    .setOriginalLossQuantity(loss)
                    .setProductLossQuantityUnit(resolveProductLossQuantityUnit(originalPayload, row, activeOrderId))
                    .setSubmitterName(row.getSubmitterName())
                    .setReviewerName(row.getReviewerName())
                    .setSubmittedAt(row.getSubmittedAt())
                    .setDevices(resolveSubmissionDevices(row, activeOrderId))
                    .setDeviceParameters(resolveSubmissionDeviceParameters(row, activeOrderId))
                    .setClearanceConfirmations(resolveClearanceConfirmations(row, activeOrderId))
                    .setMaterials(resolveSubmissionMaterials(row, activeOrderId))
                    .setLossDetails(resolveSubmissionLossDetails(row, activeOrderId));
            submissions.add(submission);
            submittedQuantity = submittedQuantity.add(row.getSubmittedQuantity());
            return submission;
        }

        private void setInputMaterials(List<MesTeamLeaderActiveOrderDetail.InputMaterialDetail> inputMaterials) {
            this.inputMaterials = List.copyOf(inputMaterials);
        }

        private void setSupplementMaterials(
                List<MesTeamLeaderActiveOrderDetail.SupplementMaterialDetail> supplementMaterials) {
            this.supplementMaterials = List.copyOf(supplementMaterials);
        }

        private void addPqcSubmission(MesTeamLeaderActiveOrderDetail.PqcSubmissionDetail submission) {
            this.pqcSubmissions.add(submission);
        }

        private Map<Long, MesTeamLeaderActiveOrderDetail.SignatureDetail> productionSubmitterSignaturesByEventId() {
            Map<Long, MesTeamLeaderActiveOrderDetail.SignatureDetail> signaturesByEventId = new LinkedHashMap<>();
            for (MesTeamLeaderActiveOrderDetail.SubmissionDetail submission : submissions) {
                if (submission.getEventId() == null || submission.getSubmitterSignature() == null) {
                    continue;
                }
                signaturesByEventId.put(submission.getEventId(), submission.getSubmitterSignature());
            }
            return signaturesByEventId;
        }

        private MesTeamLeaderActiveOrderDetail.ProcessDetail toDetail() {
            BigDecimal overageQuantity = submittedQuantity.subtract(requiredQuantityOf(process));
            if (overageQuantity.compareTo(BigDecimal.ZERO) < 0) {
                overageQuantity = BigDecimal.ZERO;
            }
            boolean quantityConflict = overageQuantity.compareTo(BigDecimal.ZERO) > 0;
            submissions.forEach(submission -> submission.setQuantityConflict(quantityConflict));
            return process
                    .setSubmittedQuantity(submittedQuantity)
                    .setSubmissionCount(submissions.size())
                    .setQuantityConflict(quantityConflict)
                    .setOverageQuantity(overageQuantity)
                    .setInputMaterials(inputMaterials)
                    .setSupplementMaterials(supplementMaterials)
                    .setSubmissions(List.copyOf(submissions))
                    .setPqcSubmissions(List.copyOf(pqcSubmissions));
        }
    }

    /** Classify the signed product branch independently from missing material attribution. */
    private static String resolveProductLossQuantityUnit(Map<?, ?> payload,
            MesTeamLeaderActiveOrderDetailReadDO row, Long activeOrderId) {
        if (!(payload.get("materialDetails") instanceof List<?> materials) || !materials.isEmpty()
                || !(payload.get("activeOrderProcess") instanceof Map<?, ?> identity)
                || !(payload.get("productionSubmitContext") instanceof Map<?, ?> context)) {
            return null;
        }
        if (!sameSignedId(identity.get("activeOrderId"), activeOrderId)
                || !sameSignedId(identity.get("routeProcessId"), row.getRouteProcessId())
                || !sameSignedId(identity.get("processId"), row.getProcessId())
                || !sameSignedId(identity.get("activeOrderProcessSnapshotId"), row.getSnapshotId())
                || !sameSignedId(context.get("activeOrderProcessSnapshotId"), row.getSnapshotId())
                || !(context.get("productionConfigSnapshotJson") instanceof String configJson)
                || configJson.isBlank()
                || !MesDeviceSelectionSnapshotCodec.sha256(configJson)
                    .equals(context.get("productionConfigSnapshotSha256"))) {
            return null;
        }
        Map<?, ?> config = parseOriginalPayload(configJson, activeOrderId);
        if (config == null || !(config.get("outputMaterialIds") instanceof List<?> outputs)
                || !outputs.isEmpty()) {
            return null;
        }
        // Reuse the existing frozen output rule so grouped/candidate outputs cannot become products.
        if (!cn.iocoder.yudao.module.mes.service.pro.route.MesOutputCompletionRule
                .candidates(JSON.parseObject(configJson), List.of()).isEmpty()) {
            return null;
        }
        return "支";
    }

    private static boolean sameSignedId(Object value, Long expected) {
        return value != null && expected != null && expected > 0
                && expected.toString().equals(value.toString());
    }

    private static List<MesTeamLeaderActiveOrderDetail.SubmissionDeviceDetail> resolveSubmissionDevices(
            MesTeamLeaderActiveOrderDetailReadDO row, Long activeOrderId) {
        Map<String, MesTeamLeaderActiveOrderDetail.SubmissionDeviceDetail> devices = new LinkedHashMap<>();
        Map<?, ?> payload = parseOriginalPayload(row.getOriginalPayloadJson(), activeOrderId);
        if (payload != null) {
            addDevicesFromValue(devices, payload.get("selectedDevice"), activeOrderId);
            addDevicesFromValue(devices, payload.get("selectedDevices"), activeOrderId);
            addDevicesFromMaterialDetails(devices, payload.get("materialDetails"), activeOrderId);
            addDevicesFromValue(devices, payload.get("deviceParameterReadings"), activeOrderId);
            addDeviceMeteringValidityFromValue(devices, payload.get("deviceMeteringValidity"), activeOrderId);
        }
        addDevice(devices, row.getEventDeviceId(), row.getEventDeviceCode(), row.getEventDeviceName());
        return List.copyOf(devices.values());
    }

    private static List<MesTeamLeaderActiveOrderDetail.LossDetail> resolveSubmissionLossDetails(
            MesTeamLeaderActiveOrderDetailReadDO row, Long activeOrderId) {
        Map<?, ?> payload = parseOriginalPayload(row.getOriginalPayloadJson(), activeOrderId);
        return resolveSubmissionLossDetails(payload == null ? null : payload.get("lossDetails"), activeOrderId);
    }

    private static List<MesTeamLeaderActiveOrderDetail.LossDetail> resolveSubmissionLossDetails(
            Object value, Long activeOrderId) {
        if (value == null) return List.of();
        if (!(value instanceof List<?> details))
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        List<MesTeamLeaderActiveOrderDetail.LossDetail> result = new ArrayList<>();
        for (Object raw : details) {
            if (!(raw instanceof Map<?, ?> detail))
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
            BigDecimal quantity = bigDecimalValue(detail.get("quantity"), activeOrderId);
            if (quantity == null || quantity.signum() < 0)
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
            Long reasonId = longValue(detail.get("reasonId"), activeOrderId);
            if (!MesFrontlineDefectReasonOption.isValidLossReasonId(reasonId)) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
            }
            result.add(new MesTeamLeaderActiveOrderDetail.LossDetail()
                    .setReasonId(reasonId)
                    .setReasonCode(requireStringValue(detail.get("reasonCode"), activeOrderId))
                    .setReasonName(requireStringValue(detail.get("reasonName"), activeOrderId))
                    .setQuantity(quantity));
        }
        return result;
    }

    private static List<MesTeamLeaderActiveOrderDetail.SubmissionMaterialDetail> resolveSubmissionMaterials(
            MesTeamLeaderActiveOrderDetailReadDO row, Long activeOrderId) {
        Map<?, ?> payload = parseOriginalPayload(row.getOriginalPayloadJson(), activeOrderId);
        if (payload == null) {
            return List.of();
        }
        Object value = payload.get("materialDetails");
        if (value == null) {
            return List.of();
        }
        if (!(value instanceof List<?> materialDetails)) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        List<MesTeamLeaderActiveOrderDetail.SubmissionMaterialDetail> rows = new ArrayList<>();
        for (Object materialDetail : materialDetails) {
            if (!(materialDetail instanceof Map<?, ?> detail)) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
            }
            Map<String, MesTeamLeaderActiveOrderDetail.SubmissionDeviceDetail> devices = new LinkedHashMap<>();
            addDevicesFromValue(devices, detail.get("selectedDevice"), activeOrderId);
            addDevicesFromValue(devices, detail.get("selectedDevices"), activeOrderId);
            addDevicesFromValue(devices, detail.get("deviceParameterReadings"), activeOrderId);
            addDeviceMeteringValidityFromValue(devices, detail.get("deviceMeteringValidity"), activeOrderId);
            rows.add(new MesTeamLeaderActiveOrderDetail.SubmissionMaterialDetail()
                    .setMaterialId(requirePositiveLongValue(detail.get("materialId"), activeOrderId))
                    .setMaterialCode(requireStringValue(detail.get("materialCode"), activeOrderId))
                    .setMaterialName(requireStringValue(detail.get("materialName"), activeOrderId))
                    .setMaterialSpecification(stringValue(detail.get("materialSpecification")))
                    .setOutputQuantity(bigDecimalValue(detail.get("outputQuantity"), activeOrderId))
                    .setLossQuantity(bigDecimalValue(detail.get("lossQuantity"), activeOrderId))
                    .setLossDetails(resolveSubmissionLossDetails(detail.get("lossDetails"), activeOrderId))
                    .setDevices(List.copyOf(devices.values()))
                    .setDeviceParameters(resolveSubmissionDeviceParameters(detail.get("deviceParameterReadings"),
                            activeOrderId))
                    .setClearanceConfirmations(resolveClearanceConfirmations(detail.get("clearanceConfirmations"),
                            activeOrderId)));
        }
        return List.copyOf(rows);
    }

    private static List<MesTeamLeaderActiveOrderDetail.SubmissionDeviceParameterDetail>
    resolveSubmissionDeviceParameters(MesTeamLeaderActiveOrderDetailReadDO row, Long activeOrderId) {
        Map<?, ?> payload = parseOriginalPayload(row.getOriginalPayloadJson(), activeOrderId);
        if (payload == null) {
            return List.of();
        }
        return resolveSubmissionDeviceParameters(payload.get("deviceParameterReadings"), activeOrderId);
    }

    private static List<MesTeamLeaderActiveOrderDetail.SubmissionDeviceParameterDetail>
    resolveSubmissionDeviceParameters(Object value, Long activeOrderId) {
        if (value == null) {
            return List.of();
        }
        if (!(value instanceof List<?> readings)) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        List<MesTeamLeaderActiveOrderDetail.SubmissionDeviceParameterDetail> rows = new ArrayList<>();
        for (Object reading : readings) {
            if (!(reading instanceof Map<?, ?> detail)) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
            }
            rows.add(new MesTeamLeaderActiveOrderDetail.SubmissionDeviceParameterDetail()
                    .setDeviceId(longValue(detail.get("deviceId"), activeOrderId))
                    .setDeviceCode(stringValue(detail.get("deviceCode")))
                    .setDeviceName(stringValue(detail.get("deviceName")))
                    .setParameterCode(requireStringValue(detail.get("parameterCode"), activeOrderId))
                    .setParameterName(stringValue(detail.get("parameterName")))
                    .setUnit(stringValue(detail.get("unit")))
                    .setValue(bigDecimalValueOrNull(detail.get("value"), activeOrderId))
                    .setTextValue(firstNonBlankString(detail.get("textValue"), detail.get("value")))
                    .setValidationMode(stringValue(detail.get("validationMode")))
                    .setRanges(detail.get("ranges") == null ? null : JsonUtils.parseArray(
                            JsonUtils.toJsonString(detail.get("ranges")), MesDeviceParameterRange.class))
                    .setLowerLimit(bigDecimalValueOrNull(detail.get("lowerLimit"), activeOrderId))
                    .setUpperLimit(bigDecimalValueOrNull(detail.get("upperLimit"), activeOrderId))
                    .setParameterStatus(stringValue(detail.get("parameterStatus"))));
        }
        return List.copyOf(rows);
    }

    private static List<MesTeamLeaderActiveOrderDetail.ClearanceConfirmationDetail> resolveClearanceConfirmations(
            MesTeamLeaderActiveOrderDetailReadDO row, Long activeOrderId) {
        Map<?, ?> payload = parseOriginalPayload(row.getOriginalPayloadJson(), activeOrderId);
        if (payload == null) {
            return List.of();
        }
        return resolveClearanceConfirmations(payload.get("clearanceConfirmations"), activeOrderId);
    }

    private static List<MesTeamLeaderActiveOrderDetail.ClearanceConfirmationDetail> resolveClearanceConfirmations(
            Object value, Long activeOrderId) {
        if (value == null) {
            return List.of();
        }
        if (!(value instanceof List<?> confirmations)) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        List<MesTeamLeaderActiveOrderDetail.ClearanceConfirmationDetail> rows = new ArrayList<>();
        for (Object confirmation : confirmations) {
            if (!(confirmation instanceof Map<?, ?> detail)) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
            }
            rows.add(new MesTeamLeaderActiveOrderDetail.ClearanceConfirmationDetail()
                    .setKey(requireStringValue(detail.get("key"), activeOrderId))
                    .setLabel(requireStringValue(detail.get("label"), activeOrderId))
                    .setConfirmed(booleanValue(detail.get("confirmed"), activeOrderId))
                    .setDescription(stringValue(detail.get("description"))));
        }
        return List.copyOf(rows);
    }

    private static Map<?, ?> parseOriginalPayload(String originalPayloadJson, Long activeOrderId) {
        if (originalPayloadJson == null || originalPayloadJson.isBlank()) {
            return null;
        }
        try {
            Map<?, ?> payload = JsonUtils.parseObject(originalPayloadJson, Map.class);
            if (payload == null) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
            }
            return payload;
        } catch (RuntimeException ex) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
    }

    private static void addDevicesFromValue(
            Map<String, MesTeamLeaderActiveOrderDetail.SubmissionDeviceDetail> devices, Object value,
            Long activeOrderId) {
        if (value instanceof List<?> rows) {
            for (Object item : rows) {
                addDevicesFromValue(devices, item, activeOrderId);
            }
            return;
        }
        if (value instanceof Map<?, ?> row) {
            addDevice(devices, longValue(row.get("deviceId"), activeOrderId), stringValue(row.get("deviceCode")),
                    stringValue(row.get("deviceName")), optionalBooleanValue(row.get("inMeteringValidityPeriod"), activeOrderId));
        }
    }

    private static void addDeviceMeteringValidityFromValue(
            Map<String, MesTeamLeaderActiveOrderDetail.SubmissionDeviceDetail> devices, Object value,
            Long activeOrderId) {
        if (value instanceof List<?> rows) {
            for (Object item : rows) {
                addDeviceMeteringValidityFromValue(devices, item, activeOrderId);
            }
            return;
        }
        if (value instanceof Map<?, ?> row && row.get("inMeteringValidityPeriod") instanceof Boolean inPeriod) {
            addDevice(devices, longValue(row.get("deviceId"), activeOrderId), stringValue(row.get("deviceCode")),
                    stringValue(row.get("deviceName")), inPeriod);
        }
    }

    private static void addDevicesFromMaterialDetails(
            Map<String, MesTeamLeaderActiveOrderDetail.SubmissionDeviceDetail> devices, Object value,
            Long activeOrderId) {
        if (!(value instanceof List<?> materialDetails)) {
            return;
        }
        for (Object materialDetail : materialDetails) {
            if (!(materialDetail instanceof Map<?, ?> detail)) {
                continue;
            }
            addDevicesFromValue(devices, detail.get("selectedDevice"), activeOrderId);
            addDevicesFromValue(devices, detail.get("selectedDevices"), activeOrderId);
            addDevicesFromValue(devices, detail.get("deviceParameterReadings"), activeOrderId);
            addDeviceMeteringValidityFromValue(devices, detail.get("deviceMeteringValidity"), activeOrderId);
        }
    }

    private static void addDevice(Map<String, MesTeamLeaderActiveOrderDetail.SubmissionDeviceDetail> devices,
                                  Long deviceId, String deviceCode, String deviceName) {
        addDevice(devices, deviceId, deviceCode, deviceName, null);
    }

    private static void addDevice(Map<String, MesTeamLeaderActiveOrderDetail.SubmissionDeviceDetail> devices,
                                  Long deviceId, String deviceCode, String deviceName,
                                  Boolean inMeteringValidityPeriod) {
        String normalizedCode = trimToNull(deviceCode);
        String normalizedName = trimToNull(deviceName);
        String key = deviceKey(deviceId, normalizedCode, normalizedName);
        if (key == null) {
            return;
        }
        MesTeamLeaderActiveOrderDetail.SubmissionDeviceDetail existing = devices.get(key);
        if (existing == null) {
            devices.put(key, new MesTeamLeaderActiveOrderDetail.SubmissionDeviceDetail()
                    .setDeviceId(deviceId)
                    .setDeviceCode(normalizedCode)
                    .setDeviceName(normalizedName)
                    .setInMeteringValidityPeriod(inMeteringValidityPeriod));
            return;
        }
        if (existing.getDeviceCode() == null && normalizedCode != null) {
            existing.setDeviceCode(normalizedCode);
        }
        if (existing.getDeviceName() == null && normalizedName != null) {
            existing.setDeviceName(normalizedName);
        }
        if (existing.getInMeteringValidityPeriod() == null && inMeteringValidityPeriod != null) {
            existing.setInMeteringValidityPeriod(inMeteringValidityPeriod);
        }
    }

    private static String deviceKey(Long deviceId, String deviceCode, String deviceName) {
        if (deviceId != null && deviceId > 0) {
            return "id:" + deviceId;
        }
        if (deviceCode != null) {
            return "code:" + deviceCode;
        }
        if (deviceName != null) {
            return "name:" + deviceName;
        }
        return null;
    }

    private static Long longValue(Object value, Long activeOrderId) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        String text = trimToNull(value);
        if (text == null) {
            return null;
        }
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException ex) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
    }

    private static Long requirePositiveLongValue(Object value, Long activeOrderId) {
        Long parsed = longValue(value, activeOrderId);
        if (parsed == null || parsed <= 0) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        return parsed;
    }

    private static String stringValue(Object value) {
        return trimToNull(value);
    }

    private static String requireStringValue(Object value, Long activeOrderId) {
        String text = trimToNull(value);
        if (text == null) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        return text;
    }

    private static BigDecimal bigDecimalValue(Object value, Long activeOrderId) {
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        if (value instanceof Number number) {
            return new BigDecimal(number.toString());
        }
        String text = trimToNull(value);
        if (text == null) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        try {
            return new BigDecimal(text);
        } catch (NumberFormatException ex) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
    }

    private static BigDecimal bigDecimalValueOrNull(Object value, Long activeOrderId) {
        if (value == null) {
            return null;
        }
        String text = trimToNull(value);
        if (text == null || "true".equalsIgnoreCase(text) || "false".equalsIgnoreCase(text)) {
            return null;
        }
        return bigDecimalValue(value, activeOrderId);
    }

    private static Boolean booleanValue(Object value, Long activeOrderId) {
        if (value instanceof Boolean bool) {
            return bool;
        }
        String text = trimToNull(value);
        if (text == null) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        if ("true".equalsIgnoreCase(text)) {
            return true;
        }
        if ("false".equalsIgnoreCase(text)) {
            return false;
        }
        throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
    }

    private static Boolean optionalBooleanValue(Object value, Long activeOrderId) {
        if (value == null) {
            return null;
        }
        String text = trimToNull(value);
        if (text == null) {
            return null;
        }
        return booleanValue(value, activeOrderId);
    }

    private static String firstNonBlankString(Object... values) {
        for (Object value : values) {
            String text = trimToNull(value);
            if (text != null) {
                return text;
            }
        }
        return null;
    }

    private static String trimToNull(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    private static String normalizePqcInspectionType(String inspectionType) {
        String text = trimToNull(inspectionType);
        return text != null && text.startsWith("PATROL") ? "PATROL" : text;
    }
}
