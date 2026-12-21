package cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolOrderProcessCompletionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolOrderProcessCompletionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseCompletionSources;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlocker;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerType;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowFailureRespVO;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStage;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionProgress;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseBatchRecordPlan;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseBatchRecordPlanCommand;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseBatchRecordWriteResult;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseBatchRecordWriter;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseBlocker;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFlow6CompletionBackfillReceipt;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderBatchRecordBackfillCommand;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseLossReportPlan;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseLossReportPlanCommand;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseLossReportWriteResult;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseLossReportWriter;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseProcessInspectionPlan;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseProcessInspectionPlanCommand;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseProcessInspectionWriteResult;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseProcessInspectionWriter;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseSourceSnapshotHasher;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Component
@lombok.extern.slf4j.Slf4j
public class MesPqcReleaseDossierPortImpl implements MesPqcReleaseDossierPort {

    private final MesProcessPoolActiveOrderMapper activeOrderMapper;
    private final MesProcessPoolActiveOrderPickListBindingMapper pickListBindingMapper;
    private final MesProWorkOrderMapper workOrderMapper;
    private final MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper;
    private final MesProcessPoolOrderProcessCompletionMapper completionMapper;
    private final MesPqcInspectionTaskMapper pqcTaskMapper;
    private final MesPqcProcessInspectionAggregateDetailMapper aggregateDetailMapper;
    private final MesProProcessPoolEventMapper eventMapper;
    private final MesProcessPoolReportAllocationMapper allocationMapper;
    private final MesProcessPoolSubmissionReviewMapper reviewMapper;
    private final MesTeamLeaderActiveOrderReleaseBatchRecordWriter batchRecordWriter;
    private final MesTeamLeaderActiveOrderReleaseProcessInspectionWriter processInspectionWriter;
    private final MesTeamLeaderActiveOrderReleaseLossReportWriter lossReportWriter;
    private final MesTeamLeaderActiveOrderReleaseSourceSnapshotHasher sourceSnapshotHasher;
    private final MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort completionReceiptPort;
    @jakarta.annotation.Resource
    private MesPqcConcessionProgressResolver concessionProgressResolver;

    public MesPqcReleaseDossierPortImpl(
            MesProcessPoolActiveOrderMapper activeOrderMapper,
            MesProcessPoolActiveOrderPickListBindingMapper pickListBindingMapper,
            MesProWorkOrderMapper workOrderMapper,
            MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper,
            MesProcessPoolOrderProcessCompletionMapper completionMapper,
            MesPqcInspectionTaskMapper pqcTaskMapper,
            MesPqcProcessInspectionAggregateDetailMapper aggregateDetailMapper,
            MesProProcessPoolEventMapper eventMapper,
            MesProcessPoolReportAllocationMapper allocationMapper,
            MesProcessPoolSubmissionReviewMapper reviewMapper,
            MesTeamLeaderActiveOrderReleaseBatchRecordWriter batchRecordWriter,
            MesTeamLeaderActiveOrderReleaseProcessInspectionWriter processInspectionWriter,
            MesTeamLeaderActiveOrderReleaseLossReportWriter lossReportWriter,
            MesTeamLeaderActiveOrderReleaseSourceSnapshotHasher sourceSnapshotHasher,
            MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort completionReceiptPort) {
        this.activeOrderMapper = activeOrderMapper;
        this.pickListBindingMapper = pickListBindingMapper;
        this.workOrderMapper = workOrderMapper;
        this.processSnapshotMapper = processSnapshotMapper;
        this.completionMapper = completionMapper;
        this.pqcTaskMapper = pqcTaskMapper;
        this.aggregateDetailMapper = aggregateDetailMapper;
        this.eventMapper = eventMapper;
        this.allocationMapper = allocationMapper;
        this.reviewMapper = reviewMapper;
        this.batchRecordWriter = batchRecordWriter;
        this.processInspectionWriter = processInspectionWriter;
        this.lossReportWriter = lossReportWriter;
        this.sourceSnapshotHasher = sourceSnapshotHasher;
        this.completionReceiptPort = completionReceiptPort;
    }

    @Override
    public MesPqcReleaseDossierPlan plan(
            MesProcessPoolActiveOrderReleaseApplicationDO application, Long actorUserId) {
        return plan(application, actorUserId, true);
    }

    @Override
    public MesPqcReleaseDossierReadiness readiness(
            MesProcessPoolActiveOrderReleaseApplicationDO application, Long actorUserId) {
        try {
            plan(application, actorUserId, false);
            return MesPqcReleaseDossierReadiness.ready();
        } catch (MesReleaseFlowBlockerException exception) {
            List<MesReleaseFlowBlocker> blockers = exception.getFailure().getBlockers();
            if (blockers == null || blockers.isEmpty()) {
                throw exception;
            }
            MesReleaseFlowBlocker blocker = blockers.get(0);
            log.warn("[EDHR_FAILURE] operation=pqcDossierReadiness tenantId={} actorUserId={} applicationId={} activeOrderId={} blockerType={} objectType={} objectId={} processId={} fieldCode={} reason={}",
                    TenantContextHolder.getTenantId(), actorUserId,
                    application == null ? null : application.getId(),
                    application == null ? null : application.getActiveOrderId(),
                    blocker.getBlockerType(), blocker.getObjectType(), blocker.getObjectId(),
                    blocker.getProcessId(), blocker.getFieldCode(), blocker.getReason());
            return MesPqcReleaseDossierReadiness.blocked(blocker.getReason(), blocker.getSuggestion());
        }
    }

    private MesPqcReleaseDossierPlan plan(
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            Long actorUserId,
            boolean lockSnapshots) {
        Long tenantId = TenantContextHolder.getTenantId();
        MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectById(application.getActiveOrderId());
        List<MesProcessPoolActiveOrderPickListBindingDO> pickListBindings =
                pickListBindingMapper.selectListByActiveOrderId(application.getActiveOrderId());
        MesProWorkOrderDO workOrder = workOrderMapper.selectById(application.getWorkOrderId());
        List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots = list(lockSnapshots
                ? processSnapshotMapper.selectListByActiveOrderIdForUpdate(application.getActiveOrderId())
                : processSnapshotMapper.selectListByActiveOrderId(application.getActiveOrderId()));
        List<MesProcessPoolOrderProcessCompletionDO> completions = list(
                completionMapper.selectListByWorkOrderIds(List.of(application.getWorkOrderId())));
        List<MesPqcInspectionTaskDO> inspectionTasks = list(
                pqcTaskMapper.selectEffectiveListByActiveOrderId(application.getActiveOrderId()));
        List<MesPqcProcessInspectionAggregateDetailDO> inspectionDetails = list(
                aggregateDetailMapper.selectInitialDetails(application.getActiveOrderId(), false));
        requireApplicationSources(application, tenantId, activeOrder, workOrder, snapshots);
        MesFlow6CompletionBackfillReceipt completionBackfillReceipt =
                requireCompletionBackfillDossier(application, tenantId);
        requirePickListSources(application, pickListBindings, completionBackfillReceipt);
        var concessions = concessionProgressResolver.evidenceByTaskId(activeOrder, inspectionTasks);
        // 与申请生成一致，只采用完工回执中冻结的不足进度确认。
        if (MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer
                .parseExact(completionBackfillReceipt.getFormalSourceSnapshotJson()).path("confirmIncompleteProgress").asBoolean(false)) {
            inspectionTasks = inspectionTasks.stream().filter(task -> task != null
                    && MesPqcInspectionProgress.isCompleted(task, concessions.keySet())).toList();
        }
        String currentSourceHash = sourceSnapshotHasher.hash(
                new MesTeamLeaderActiveOrderReleaseSourceSnapshotHasher.Input(
                        tenantId, activeOrder, workOrder, pickListBindings, snapshots, completions,
                        inspectionTasks, inspectionDetails, List.copyOf(concessions.values())));
        if (!Objects.equals(application.getSourceSnapshotHash(), currentSourceHash)) {
            throw blocker(MesReleaseFlowBlockerType.FROZEN_ROUTE_SOURCE_REQUIRED, application, null,
                    "authoritative production or inspection sources changed after SP-1");
        }
        return new MesPqcReleaseDossierPlan()
                .setSourceSnapshotHash(currentSourceHash)
                .setCompletionBackfillDossier(true)
                .setCompletionBackfillReceipt(completionBackfillReceipt);
    }

    @Override
    public MesPqcReleaseDossierPlan planForActiveOrder(Long activeOrderId, Long actorUserId) {
        Long tenantId = TenantContextHolder.getTenantId();
        MesProcessPoolActiveOrderDO activeOrder = activeOrderId == null ? null
                : activeOrderMapper.selectById(activeOrderId);
        if (activeOrder == null) {
            throw new IllegalStateException("STAGE2_5_FIXTURE_INVALID");
        }
        var pickListBindings = pickListBindingMapper.selectListByActiveOrderId(activeOrderId);
        MesProWorkOrderDO workOrder = workOrderMapper.selectById(activeOrder.getWorkOrderId());
        List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots = list(
                processSnapshotMapper.selectListByActiveOrderIdForUpdate(activeOrderId));
        List<MesProcessPoolOrderProcessCompletionDO> completions = list(
                completionMapper.selectListByWorkOrderIds(List.of(activeOrder.getWorkOrderId())));
        List<MesPqcInspectionTaskDO> inspectionTasks = list(
                pqcTaskMapper.selectEffectiveListByActiveOrderId(activeOrderId));
        List<MesPqcProcessInspectionAggregateDetailDO> inspectionDetails = list(
                aggregateDetailMapper.selectInitialDetails(activeOrderId, false));
        MesProcessPoolActiveOrderReleaseApplicationDO application =
                new MesProcessPoolActiveOrderReleaseApplicationDO()
                        .setActiveOrderId(activeOrder.getId())
                        .setWorkOrderId(workOrder == null ? null : workOrder.getId())
                        .setWorkOrderCode(workOrder == null ? null : workOrder.getCode())
                        .setRouteId(activeOrder.getRouteId())
                        .setRouteVersionId(activeOrder.getRouteVersionId())
                        .setProductId(workOrder == null ? null : workOrder.getProductId())
                        .setBatchCode(workOrder == null ? null : workOrder.getBatchCode());
        requireApplicationSources(application, tenantId, activeOrder, workOrder, snapshots);
        var receipt = pickListBindings != null && pickListBindings.isEmpty()
                ? requireCompletionBackfillDossier(application, tenantId) : null;
        requirePickListSources(application, pickListBindings, receipt);
        String currentSourceHash = sourceSnapshotHasher.hash(
                new MesTeamLeaderActiveOrderReleaseSourceSnapshotHasher.Input(
                        tenantId, activeOrder, workOrder, pickListBindings, snapshots, completions,
                        inspectionTasks, inspectionDetails,
                        List.copyOf(concessionProgressResolver.evidenceByTaskId(activeOrder, inspectionTasks).values())));
        application.setSourceSnapshotHash(currentSourceHash);
        MesTeamLeaderActiveOrderReleaseBatchRecordPlan batchPlan = batchRecordWriter.plan(
                new MesTeamLeaderActiveOrderReleaseBatchRecordPlanCommand()
                        .setTenantId(tenantId)
                        .setActiveOrderId(activeOrderId)
                        .setCompletionReceipt(receipt)
                        .setPickListBindingIds(pickListBindings.stream()
                                .map(MesProcessPoolActiveOrderPickListBindingDO::getId).toList())
                        .setWorkOrderId(activeOrder.getWorkOrderId())
                        .setRouteId(activeOrder.getRouteId())
                        .setRouteVersionId(activeOrder.getRouteVersionId())
                        .setDccProjectCodeId(activeOrder.getDccProjectCodeId())
                        .setProductId(workOrder.getProductId())
                        .setBatchCode(workOrder.getBatchCode())
                        .setApplicantUserId(actorUserId)
                        .setWorkOrder(workOrder)
                        .setSourceSnapshotHash(currentSourceHash)
                        .setProcessSources(loadBatchRecordSources(application, snapshots, completions)));
        MesTeamLeaderActiveOrderReleaseProcessInspectionPlan inspectionPlan = processInspectionWriter.plan(
                new MesTeamLeaderActiveOrderReleaseProcessInspectionPlanCommand()
                        .setTenantId(tenantId)
                        .setActiveOrderId(activeOrderId)
                        .setWorkOrderId(activeOrder.getWorkOrderId())
                        .setProductId(workOrder.getProductId())
                        .setRouteId(activeOrder.getRouteId())
                        .setRouteVersionId(activeOrder.getRouteVersionId())
                        .setBatchCode(workOrder.getBatchCode())
                        .setSourceSnapshotHash(currentSourceHash));
        MesTeamLeaderActiveOrderReleaseLossReportPlan lossPlan = lossReportWriter.plan(
                new MesTeamLeaderActiveOrderReleaseLossReportPlanCommand()
                        .setTenantId(tenantId)
                        .setActiveOrderId(activeOrderId)
                        .setWorkOrderId(activeOrder.getWorkOrderId())
                        .setRouteId(activeOrder.getRouteId())
                        .setRouteVersionId(activeOrder.getRouteVersionId())
                        .setProductId(workOrder.getProductId())
                        .setBatchCode(workOrder.getBatchCode())
                        .setSourceSnapshotHash(currentSourceHash)
                        .setProcessSnapshots(snapshots));
        requireFormalPlan(application, batchPlan, inspectionPlan, lossPlan);
        return new MesPqcReleaseDossierPlan()
                .setSourceSnapshotHash(currentSourceHash)
                .setBatchRecordPlan(batchPlan)
                .setProcessInspectionPlan(inspectionPlan)
                .setLossReportPlan(lossPlan);
    }

    @Override
    public MesPqcReleaseDossierWriteResult write(MesPqcReleaseDossierPlan plan, Long batchExecutionId) {
        if (Boolean.TRUE.equals(plan.getCompletionBackfillDossier())) {
            return writeCompletionBackfillDossier(plan);
        }
        MesTeamLeaderActiveOrderReleaseBatchRecordWriteResult batchWrite =
                batchRecordWriter.write(plan.getBatchRecordPlan(), batchExecutionId);
        MesTeamLeaderActiveOrderReleaseProcessInspectionWriteResult inspectionWrite =
                processInspectionWriter.write(plan.getProcessInspectionPlan(), batchExecutionId);
        MesTeamLeaderActiveOrderReleaseLossReportWriteResult lossWrite =
                lossReportWriter.write(plan.getLossReportPlan(), batchExecutionId);
        requireFormalWrite(plan, batchExecutionId, batchWrite, inspectionWrite, lossWrite);
        return new MesPqcReleaseDossierWriteResult()
                .setBatchRecordEvidenceIds(copy(batchWrite.getBatchRecordExecutionIds()))
                .setProcessInspectionEvidenceIds(copy(inspectionWrite.getBatchRecordExecutionIds()))
                .setProcessInspectionFormCenterInstanceIds(copy(inspectionWrite.getFormCenterInstanceIds()))
                .setLossReportEvidenceIds(copy(lossWrite.getBatchRecordExecutionIds()))
                .setLossReportFormCenterInstanceIds(copy(lossWrite.getFormCenterInstanceIds()))
                .setLossReportFieldAuditIds(copy(lossWrite.getFieldAuditIds()))
                .setLossReportFieldAuditHeadHashes(lossWrite.getFieldAuditHeadHashes() == null ? List.of()
                        : List.copyOf(lossWrite.getFieldAuditHeadHashes()))
                .setLossReportStatus(lossWrite.getLossReportStatus())
                .setHasActualLoss(lossWrite.getHasActualLoss())
                .setLossQuantity(lossWrite.getLossQuantity())
                .setSourceSnapshotHash(lossWrite.getSourceSnapshotHash());
    }

    private void requireApplicationSources(
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            Long tenantId,
            MesProcessPoolActiveOrderDO activeOrder,
            MesProWorkOrderDO workOrder,
            List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots) {
        if (tenantId == null || tenantId <= 0 || activeOrder == null || workOrder == null || snapshots.isEmpty()
                || !Objects.equals(application.getWorkOrderId(), activeOrder.getWorkOrderId())
                || !Objects.equals(application.getRouteId(), activeOrder.getRouteId())
                || !Objects.equals(application.getRouteVersionId(), activeOrder.getRouteVersionId())
                || !Objects.equals(application.getProductId(), workOrder.getProductId())
                || !Objects.equals(application.getBatchCode(), StrUtil.trim(workOrder.getBatchCode()))) {
            throw blocker(MesReleaseFlowBlockerType.FROZEN_ROUTE_SOURCE_REQUIRED, application, null,
                    "release application no longer matches the frozen active-order sources");
        }
    }

    private void requirePickListSources(MesProcessPoolActiveOrderReleaseApplicationDO application,
                                        List<MesProcessPoolActiveOrderPickListBindingDO> bindings,
                                        MesFlow6CompletionBackfillReceipt receipt) {
        if (bindings == null || (bindings.isEmpty() && !MesTeamLeaderBatchRecordBackfillCommand.hasMissingPickList(receipt))
                || bindings.stream().anyMatch(binding -> binding == null || binding.getId() == null
                || binding.getPickListId() == null || StrUtil.isBlank(binding.getSourceSnapshotHash()))) {
            throw blocker(MesReleaseFlowBlockerType.FROZEN_ROUTE_SOURCE_REQUIRED, application, null,
                    "活跃订单缺少完整领料绑定或正式缺领料回执");
        }
    }

    private MesFlow6CompletionBackfillReceipt requireCompletionBackfillDossier(
            MesProcessPoolActiveOrderReleaseApplicationDO application, Long tenantId) {
        if (completionReceiptPort == null) {
            throw blocker(MesReleaseFlowBlockerType.BATCH_RECORD_SOURCE_REQUIRED, application, null,
                    "P2 completion/backfill receipt reader is not configured");
        }
        MesFlow6CompletionBackfillReceipt receipt =
                completionReceiptPort.getByActiveOrderId(application.getActiveOrderId(), tenantId);
        if (!validCompletionBackfillDossier(application, tenantId, receipt)) {
            throw blocker(MesReleaseFlowBlockerType.BATCH_RECORD_SOURCE_REQUIRED, application, null,
                    "P2 completion/backfill receipt does not match this release application");
        }
        return receipt;
    }

    private boolean validCompletionBackfillDossier(
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            Long tenantId,
            MesFlow6CompletionBackfillReceipt receipt) {
        if (receipt == null
                || !Objects.equals(tenantId, receipt.getTenantId())
                || !Objects.equals(application.getActiveOrderId(), receipt.getActiveOrderId())
                || !Objects.equals(application.getWorkOrderId(), receipt.getWorkOrderId())
                || !Objects.equals(application.getRouteId(), receipt.getRouteId())
                || !Objects.equals(application.getRouteVersionId(), receipt.getRouteVersionId())
                || !Objects.equals(application.getBatchCode(), receipt.getBatchCode())
                || !MesFlow6CompletionBackfillReceipt.STATUS_BACKFILL_SUCCEEDED.equals(receipt.getStatus())
                || !MesProcessPoolActiveOrderCompletionReceiptDO.BACKFILL_STATUS_SUCCESS
                .equals(receipt.getBatchRecordStatus())
                || !MesProcessPoolActiveOrderCompletionReceiptDO.BACKFILL_STATUS_SUCCESS
                .equals(receipt.getProcessInspectionStatus())
                || receipt.getBatchRecordId() == null
                || receipt.getProcessInspectionId() == null
                || StrUtil.isBlank(receipt.getSourceSnapshotHash())
                || StrUtil.isBlank(receipt.getFormalSourceSnapshotJson())
                || StrUtil.isBlank(receipt.getSignatureSnapshotJson())
                || StrUtil.isBlank(receipt.getBatchRecordSourceIdsJson())
                || StrUtil.isBlank(receipt.getProcessInspectionSourceIdsJson())) {
            return false;
        }
        var sources = requireCompletionSources(receipt);
        if (sources.pendingLoss()) return true;
        if (receipt.getLossQuantity() == null || receipt.getLossQuantity().signum() < 0) {
            return false;
        }
        if (Boolean.TRUE.equals(receipt.getHasActualLoss())) {
            return MesProcessPoolActiveOrderCompletionReceiptDO.LOSS_REPORT_STATUS_SUCCESS
                    .equals(receipt.getLossReportStatus())
                    && receipt.getLossQuantity().signum() > 0
                    && receipt.getLossRecordId() != null;
        }
        return MesProcessPoolActiveOrderCompletionReceiptDO.LOSS_REPORT_STATUS_NOT_REQUIRED
                .equals(receipt.getLossReportStatus())
                && receipt.getLossQuantity().signum() == 0
                && receipt.getLossRecordId() == null
                && StrUtil.isNotBlank(receipt.getZeroLossConfirmationSnapshot());
    }

    private MesReleaseCompletionSources requireCompletionSources(MesFlow6CompletionBackfillReceipt receipt) {
        try {
            return MesReleaseCompletionSources.read(receipt);
        } catch (IllegalArgumentException ex) {
            var failure = blocker(MesReleaseFlowBlockerType.BATCH_RECORD_SOURCE_REQUIRED, null, null,
                    "完工回执的生产、检验或损耗来源不一致");
            failure.initCause(ex);
            throw failure;
        }
    }

    private MesPqcReleaseDossierWriteResult writeCompletionBackfillDossier(MesPqcReleaseDossierPlan plan) {
        MesFlow6CompletionBackfillReceipt receipt = plan.getCompletionBackfillReceipt();
        if (receipt == null) {
            throw blocker(MesReleaseFlowBlockerType.BATCH_RECORD_SOURCE_REQUIRED, null, null,
                    "P2 completion/backfill receipt is missing from the release dossier plan");
        }
        var sources = requireCompletionSources(receipt);
        return new MesPqcReleaseDossierWriteResult()
                .setBatchRecordEvidenceIds(sources.productionEmpty() ? List.of() : List.of(receipt.getBatchRecordId()))
                .setProcessInspectionEvidenceIds(sources.inspection().isEmpty() ? List.of() : List.of(receipt.getProcessInspectionId()))
                .setProcessInspectionFormCenterInstanceIds(List.of())
                .setLossReportEvidenceIds(Boolean.TRUE.equals(receipt.getHasActualLoss())
                        ? List.of(receipt.getLossRecordId()) : List.of())
                .setLossReportFormCenterInstanceIds(List.of())
                .setLossReportFieldAuditIds(List.of())
                .setLossReportFieldAuditHeadHashes(List.of())
                .setLossReportStatus(receipt.getLossReportStatus())
                .setHasActualLoss(receipt.getHasActualLoss())
                .setLossQuantity(receipt.getLossQuantity())
                .setSourceSnapshotHash(plan.getSourceSnapshotHash());
    }

    private List<MesTeamLeaderActiveOrderReleaseBatchRecordPlanCommand.ProcessSource> loadBatchRecordSources(
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots,
            List<MesProcessPoolOrderProcessCompletionDO> completions) {
        List<MesProcessPoolReportAllocationDO> targetAllocations = allocationMapper
                .selectListByActiveOrderIdForUpdate(application.getActiveOrderId());
        if (targetAllocations == null || targetAllocations.stream().anyMatch(item -> item == null
                || item.getEventId() == null || item.getReviewId() == null
                || item.getAllocatedQuantity() == null || item.getAllocatedQuantity().signum() < 0
                || !Objects.equals(application.getWorkOrderId(), item.getWorkOrderId())
                || !Objects.equals(application.getActiveOrderId(), item.getActiveOrderId()))) {
            throw blocker(MesReleaseFlowBlockerType.BATCH_RECORD_SOURCE_REQUIRED, application, null,
                    "target active-order allocation evidence is incomplete");
        }
        targetAllocations = targetAllocations.stream().filter(item -> item.getAllocatedQuantity().signum() > 0).toList();
        List<Long> sourceEventIds = targetAllocations.stream().map(MesProcessPoolReportAllocationDO::getEventId).distinct().toList();
        List<MesProProcessPoolEventDO> allEvents = sourceEventIds.isEmpty() ? List.of()
                : list(eventMapper.selectProductionSubmitsByIdsForUpdate(sourceEventIds));
        if (!allEvents.stream().map(MesProProcessPoolEventDO::getId).toList().containsAll(sourceEventIds)) {
            throw blocker(MesReleaseFlowBlockerType.BATCH_RECORD_SOURCE_REQUIRED, application, null,
                    "allocated production source events are missing");
        }
        List<MesTeamLeaderActiveOrderReleaseBatchRecordPlanCommand.ProcessSource> sources = new ArrayList<>();
        for (MesProcessPoolActiveOrderProcessSnapshotDO snapshot : snapshots) {
            MesProcessPoolOrderProcessCompletionDO completion = completions.stream()
                    .filter(item -> Objects.equals(snapshot.getRouteProcessId(), item.getRouteProcessId())
                            && Objects.equals(snapshot.getProcessId(), item.getProcessId()))
                    .findFirst().orElse(null);
            List<MesProProcessPoolEventDO> events = allEvents.stream()
                    .filter(item -> Objects.equals(snapshot.getRouteProcessId(), item.getRouteProcessId())
                            && Objects.equals(snapshot.getProcessId(), item.getProcessId()))
                    .toList();
            List<MesProcessPoolReportAllocationDO> allocations = targetAllocations.stream()
                    .filter(item -> Objects.equals(snapshot.getRouteProcessId(), item.getRouteProcessId())
                            && Objects.equals(snapshot.getProcessId(), item.getProcessId())).toList();
            List<MesProcessPoolSubmissionReviewDO> reviews = allocations.stream()
                    .map(MesProcessPoolReportAllocationDO::getReviewId).distinct()
                    .map(reviewMapper::selectById).toList();
            sources.add(new MesTeamLeaderActiveOrderReleaseBatchRecordPlanCommand.ProcessSource()
                    .setSnapshot(snapshot)
                    .setCompletion(completion)
                    .setSourceEvents(events)
                    .setAllocations(allocations)
                    .setReviews(reviews));
        }
        return List.copyOf(sources);
    }

    private void requireFormalPlan(
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            MesTeamLeaderActiveOrderReleaseBatchRecordPlan batchPlan,
            MesTeamLeaderActiveOrderReleaseProcessInspectionPlan inspectionPlan,
            MesTeamLeaderActiveOrderReleaseLossReportPlan lossPlan) {
        if (batchPlan == null || batchPlan.getPreparedProcesses() == null
                || batchPlan.getPreparedProcesses().isEmpty()) {
            throw blocker(MesReleaseFlowBlockerType.BATCH_RECORD_SOURCE_REQUIRED, application, null,
                    "formal batch-record plan is missing");
        }
        requireNoBlockers(application, MesReleaseFlowBlockerType.BATCH_RECORD_SOURCE_REQUIRED, batchPlan.getBlockers());
        if (batchPlan.getPreparedProcesses().stream().anyMatch(item -> item.getBinding() == null
                || StrUtil.isBlank(item.getBinding().getBatchRecordReportId()))) {
            throw blocker(MesReleaseFlowBlockerType.BATCH_RECORD_SOURCE_REQUIRED, application, null,
                    "formBindings cannot replace the formal per-process batch-record report binding");
        }
        if (inspectionPlan == null || inspectionPlan.getPreparedInspections() == null
                || inspectionPlan.getPreparedInspections().isEmpty()) {
            throw blocker(MesReleaseFlowBlockerType.PROCESS_INSPECTION_SOURCE_REQUIRED, application, null,
                    "formal process-inspection plan is missing");
        }
        requireNoBlockers(application, MesReleaseFlowBlockerType.PROCESS_INSPECTION_SOURCE_REQUIRED,
                inspectionPlan.getBlockers());
        if (inspectionPlan.getPreparedInspections().stream().anyMatch(item -> item.getBinding() == null
                || StrUtil.isBlank(item.getBinding().getBatchRecordReportId()))) {
            throw blocker(MesReleaseFlowBlockerType.PROCESS_INSPECTION_SOURCE_REQUIRED, application, null,
                    "formBindings cannot replace the formal process-inspection report binding");
        }
        if (lossPlan == null || lossPlan.getPreparedReports() == null) {
            throw blocker(MesReleaseFlowBlockerType.LOSS_REPORT_SOURCE_REQUIRED, application, null,
                    "formal loss-report plan is missing");
        }
        requireNoBlockers(application, MesReleaseFlowBlockerType.LOSS_REPORT_SOURCE_REQUIRED, lossPlan.getBlockers());
        boolean noLossPlan = lossPlan.getPreparedReports().isEmpty()
                && "NO_LOSS".equals(lossPlan.getLossDecision())
                && Boolean.FALSE.equals(lossPlan.getHasActualLoss())
                && lossPlan.getLossQuantity() != null && lossPlan.getLossQuantity().signum() == 0
                && lossPlan.getProcessDecisions() != null && !lossPlan.getProcessDecisions().isEmpty()
                && lossPlan.getProcessDecisions().stream().allMatch(item ->
                "NO_LOSS".equals(item.getDecision()) && Boolean.FALSE.equals(item.getHasActualLoss())
                        && item.getLossQuantity() != null && item.getLossQuantity().signum() == 0);
        if (!noLossPlan && lossPlan.getPreparedReports().isEmpty()) {
            throw blocker(MesReleaseFlowBlockerType.LOSS_REPORT_SOURCE_REQUIRED, application, null,
                    "formal loss-report plan has no REQUIRED process and no explicit NO_LOSS receipt");
        }
        if (lossPlan.getPreparedReports().stream().anyMatch(item -> item.getBinding() == null
                || StrUtil.isBlank(item.getBinding().getBatchRecordReportId()))) {
            throw blocker(MesReleaseFlowBlockerType.LOSS_REPORT_SOURCE_REQUIRED, application, null,
                    "formBindings cannot replace the formal loss-report binding");
        }
    }

    private void requireNoBlockers(
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            MesReleaseFlowBlockerType type,
            List<MesTeamLeaderActiveOrderReleaseBlocker> blockers) {
        if (blockers != null && !blockers.isEmpty()) {
            throw blocker(type, application, blockers.get(0), blockers.get(0).getReason());
        }
    }

    private void requireFormalWrite(
            MesPqcReleaseDossierPlan plan,
            Long batchExecutionId,
            MesTeamLeaderActiveOrderReleaseBatchRecordWriteResult batchWrite,
            MesTeamLeaderActiveOrderReleaseProcessInspectionWriteResult inspectionWrite,
            MesTeamLeaderActiveOrderReleaseLossReportWriteResult lossWrite) {
        if (batchWrite == null || inspectionWrite == null || lossWrite == null
                || !"BATCH_RECORD".equals(batchWrite.getDocumentType())
                || !"PROCESS_INSPECTION".equals(inspectionWrite.getDocumentType())
                || !"LOSS_REPORT".equals(lossWrite.getDocumentType())
                || !Objects.equals(plan.getBatchRecordPlan().getSourceObjectIds(), batchWrite.getSourceObjectIds())
                || !Objects.equals(plan.getBatchRecordPlan().getSourceValueHashes(), batchWrite.getSourceValueHashes())
                || !Objects.equals(plan.getProcessInspectionPlan().getSourceObjectIds(), inspectionWrite.getSourceObjectIds())
                || !Objects.equals(plan.getProcessInspectionPlan().getSourceValueHashes(), inspectionWrite.getSourceValueHashes())
                || !Objects.equals(plan.getLossReportPlan().getSourceObjectIds(), lossWrite.getSourceObjectIds())
                || !Objects.equals(plan.getLossReportPlan().getSourceValueHashes(), lossWrite.getSourceValueHashes())) {
            throw blocker(MesReleaseFlowBlockerType.BATCH_RECORD_SOURCE_REQUIRED, null, null,
                    "writer receipt does not match the planned formal source evidence");
        }
        requireNoWriteBlockers(batchExecutionId, MesReleaseFlowBlockerType.BATCH_RECORD_SOURCE_REQUIRED,
                batchWrite.getBlockers());
        requireNoWriteBlockers(batchExecutionId, MesReleaseFlowBlockerType.PROCESS_INSPECTION_SOURCE_REQUIRED,
                inspectionWrite.getBlockers());
        requireNoWriteBlockers(batchExecutionId, MesReleaseFlowBlockerType.LOSS_REPORT_SOURCE_REQUIRED,
                lossWrite.getBlockers());
        if (empty(batchWrite.getBatchRecordExecutionIds())) {
            throw blocker(MesReleaseFlowBlockerType.BATCH_RECORD_SOURCE_REQUIRED, null, null,
                    "writer did not return batch-record evidence sets");
        }
        if (empty(inspectionWrite.getBatchRecordExecutionIds())
                && empty(inspectionWrite.getFormCenterInstanceIds())) {
            throw blocker(MesReleaseFlowBlockerType.PROCESS_INSPECTION_SOURCE_REQUIRED, null, null,
                    "writer did not return process-inspection evidence sets");
        }
        if (empty(inspectionWrite.getFieldAuditIds()) || empty(inspectionWrite.getFieldAuditHeadHashes())) {
            throw blocker(MesReleaseFlowBlockerType.PROCESS_INSPECTION_SOURCE_REQUIRED, null, null,
                    "writer did not return process-inspection field audit evidence");
        }
        boolean successLoss = "SUCCESS".equals(lossWrite.getLossReportStatus())
                && Boolean.TRUE.equals(lossWrite.getHasActualLoss())
                && lossWrite.getLossQuantity() != null && lossWrite.getLossQuantity().signum() > 0
                && (!empty(lossWrite.getBatchRecordExecutionIds()) || !empty(lossWrite.getFormCenterInstanceIds()))
                && !empty(lossWrite.getFieldAuditIds()) && !empty(lossWrite.getFieldAuditHeadHashes());
        boolean notRequiredLoss = "NOT_REQUIRED".equals(lossWrite.getLossReportStatus())
                && Boolean.FALSE.equals(lossWrite.getHasActualLoss())
                && lossWrite.getLossQuantity() != null && lossWrite.getLossQuantity().signum() == 0
                && empty(lossWrite.getBatchRecordExecutionIds()) && empty(lossWrite.getFormCenterInstanceIds());
        if (!successLoss && !notRequiredLoss) {
            throw blocker(MesReleaseFlowBlockerType.LOSS_REPORT_SOURCE_REQUIRED, null, null,
                    "loss writer receipt must explicitly be SUCCESS or NOT_REQUIRED with matching quantity and evidence");
        }
    }

    private void requireNoWriteBlockers(
            Long batchExecutionId,
            MesReleaseFlowBlockerType type,
            List<MesTeamLeaderActiveOrderReleaseBlocker> blockers) {
        if (blockers != null && !blockers.isEmpty()) {
            throw blocker(type, null, blockers.get(0), blockers.get(0).getReason())
                    ;
        }
    }

    private boolean empty(List<?> values) {
        return values == null || values.isEmpty();
    }

    private <T> List<T> copy(List<T> values) {
        return values == null ? List.of() : List.copyOf(values);
    }

    private <T> List<T> list(List<T> values) {
        return values == null ? List.of() : values;
    }

    private MesReleaseFlowBlockerException blocker(
            MesReleaseFlowBlockerType type,
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            MesTeamLeaderActiveOrderReleaseBlocker source,
            String reason) {
        String message = StrUtil.blankToDefault(reason, "formal production release source is unavailable");
        return new MesReleaseFlowBlockerException(message, new MesReleaseFlowFailureRespVO()
                .setStage(MesReleaseFlowStage.SP_2)
                .setCurrentStatus(application == null ? null : application.getApplicationStatus())
                .setBlockers(List.of(new MesReleaseFlowBlocker()
                        .setBlockerType(type)
                        .setObjectType(source == null ? "RELEASE_DOSSIER" : source.getObjectType())
                        .setObjectId(source == null || source.getObjectId() == null
                                ? application == null ? null : String.valueOf(application.getId())
                                : source.getObjectId())
                        .setObjectCode(source == null ? null : source.getObjectCode())
                        .setRouteProcessId(source == null ? null : source.getRouteProcessId())
                        .setProcessId(source == null ? null : source.getProcessId())
                        .setFieldCode(source == null ? null : source.getFieldCode())
                        .setCellKey(source == null ? null : source.getCellKey())
                        .setReason(message)
                        .setSuggestion(source == null ? "repair the formal source binding before retrying"
                                : source.getSuggestion()))));
    }
}
