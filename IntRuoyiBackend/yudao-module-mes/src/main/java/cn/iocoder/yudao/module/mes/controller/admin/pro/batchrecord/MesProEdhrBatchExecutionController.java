package cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord;

import io.swagger.v3.oas.annotations.Operation;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionOpenOrCreateReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchHistoryRowRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionQualityRejectReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionReexecuteReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionRouteOptionRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionReviewTimelineRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.gxpaudit.MesGxpAuditControllerSupport;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionSpecialNodeAttachmentPrepareUploadReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionSpecialNodeAttachmentPrepareUploadRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionSpecialNodeAttachmentDeletePendingReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionSpecialNodeAttachmentSavePendingReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionSpecialNodeAttachmentVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionSpecialNodeCompleteReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionSpecialNodeSkipReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionTaskOpenReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionTaskOpenRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionTaskPreviewRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrBatchTraceCaptureReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrBatchTraceReleaseDecisionReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrBatchTraceabilityRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrBatchTraceSourcePrecheckRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrBatchTraceTxCReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchWorkbenchRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrLocalStateSampleReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrLocalStateSampleRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrStage4DossierUploadSimulationReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrStage5FinalReleaseSimulationReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.MesProcessPoolTeamLeaderController;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderDetailRespVO;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchActiveOrderDetailService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchTraceabilityService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderDetail;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchTraceSourcePrecheckCommand;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchTraceTxCProducer;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchWorkbenchService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrLocalStateSampleService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrRehearsalReadinessCommand;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrRehearsalReadinessResult;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrRehearsalReadinessService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrSpecialNodeAttachment;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrSpecialNodeAttachmentPrepareUploadCommand;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrSpecialNodeAttachmentPrepareUploadResult;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderDetail;
import cn.iocoder.yudao.module.mes.service.pro.simulation.stage4.MesStage4DossierUploadSimulationCommand;
import cn.iocoder.yudao.module.mes.service.pro.simulation.stage4.MesStage4DossierUploadSimulationResult;
import cn.iocoder.yudao.module.mes.service.pro.simulation.stage4.MesStage4DossierUploadSimulationService;
import cn.iocoder.yudao.module.mes.service.pro.simulation.stage5.MesStage5FinalReleaseSimulationCommand;
import cn.iocoder.yudao.module.mes.service.pro.simulation.stage5.MesStage5FinalReleaseSimulationResult;
import cn.iocoder.yudao.module.mes.service.pro.simulation.stage5.MesStage5FinalReleaseSimulationService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.report.MesProductionReleaseReportAttachmentPrepareCommand;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.report.MesProductionReleaseReportAttachmentPrepareResult;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.report.MesProductionReleaseReportNodeCompleteCommand;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.report.MesProductionReleaseReportService;
import cn.iocoder.yudao.module.system.controller.admin.gxpaudit.vo.GxpAuditEventPageReqVO;
import cn.iocoder.yudao.module.system.controller.admin.gxpaudit.vo.GxpAuditEventRespVO;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditQueryService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/mes/pro/edhr-batch-execution")
@Validated
public class MesProEdhrBatchExecutionController {

    @Resource
    private MesProEdhrBatchExecutionService batchExecutionService;
    @Resource
    private MesProEdhrBatchActiveOrderDetailService batchActiveOrderDetailService;
    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderProductionMaterialService productionMaterialService;
    @Resource
    private MesProEdhrBatchTraceabilityService batchTraceabilityService;
    @Resource
    private MesProEdhrBatchTraceTxCProducer batchTraceTxCProducer;
    @Resource
    private MesProEdhrBatchWorkbenchService batchWorkbenchService;
    @Resource
    private MesProEdhrRehearsalReadinessService rehearsalReadinessService;
    @Resource
    private MesProEdhrLocalStateSampleService localStateSampleService;
    @Resource
    private MesStage4DossierUploadSimulationService stage4DossierUploadSimulationService;
    @Resource
    private MesStage5FinalReleaseSimulationService stage5FinalReleaseSimulationService;
    @Resource
    private MesProductionReleaseReportService productionReleaseReportService;
    @Resource
    private GxpAuditQueryService gxpAuditQueryService;
    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesActiveOrderDossierFileService dossierFileService;

    @GetMapping("/active-order-dossier-files")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:query')")
    public CommonResult<cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesActiveOrderDossierFileService.Result> getActiveOrderDossierFiles(
            @RequestParam(value = "batchExecutionId", required = false) Long batchExecutionId,
            @RequestParam(value = "activeOrderId", required = false) Long activeOrderId) {
        return success(dossierFileService.listForBatchScope(SecurityFrameworkUtils.getLoginUserId(), batchExecutionId, activeOrderId));
    }

    @GetMapping("/page")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:query')")
    public CommonResult<PageResult<EdhrBatchExecutionRespVO>> getPage(@Valid EdhrBatchExecutionPageReqVO reqVO) {
        return success(batchExecutionService.getPage(reqVO));
    }

    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrVoidedOrderHistoryService voidedOrderHistory;

    @GetMapping("/voided-order-history-page")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:query')")
    public CommonResult<PageResult<EdhrBatchHistoryRowRespVO>> getVoidedOrderHistoryPage(@Valid EdhrBatchExecutionPageReqVO reqVO) {
        return success(voidedOrderHistory.getPage(reqVO));
    }

    @GetMapping("/history-page")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:query')")
    public CommonResult<PageResult<EdhrBatchHistoryRowRespVO>> getHistoryPage(@Valid EdhrBatchExecutionPageReqVO reqVO) {
        return success(batchExecutionService.getHistoryPage(reqVO));
    }

    @GetMapping("/get")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:query')")
    public CommonResult<EdhrBatchExecutionRespVO> get(@RequestParam("id") Long id) {
        return success(batchExecutionService.get(id));
    }

    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesReleasedRecordCorrectionService releasedCorrections;

    @PostMapping("/released-parameter")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:query') and @ss.hasPermission('mes:pro-edhr-release:approve')")
    public CommonResult<Boolean> correctReleasedParameter(
            @Valid @RequestBody cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesReleasedParameterService.Change change) {
        releasedCorrections.change(new cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesReleasedRecordCorrectionService.Change(
                change.batchId(),change.fieldKey(),change.revision(),change.value(),change.reason(),change.password()));
        return success(true);
    }

    @GetMapping("/released-corrections")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:query')")
    public CommonResult<List<cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesReleasedRecordCorrectionService.FieldView>> getReleasedCorrections(@RequestParam("batchId") Long batchId) {
        return success(releasedCorrections.list(batchId));
    }

    @PostMapping("/released-corrections")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:query') and @ss.hasPermission('mes:pro-edhr-release:approve')")
    public CommonResult<Boolean> correctReleasedRecord(@Valid @RequestBody cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesReleasedRecordCorrectionService.Change change) {
        releasedCorrections.change(change);
        return success(true);
    }

    @GetMapping("/active-order-detail")
    @Operation(summary = "查看批次关联活跃订单详情")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:query')")
    public CommonResult<MesTeamLeaderActiveOrderDetailRespVO> getActiveOrderDetail(
            @RequestParam(value = "batchExecutionId", required = false) Long batchExecutionId,
            @RequestParam(value = "activeOrderId", required = false) Long activeOrderId) {
        MesTeamLeaderActiveOrderDetail detail = activeOrderId != null
                ? batchActiveOrderDetailService.getDetailByActiveOrderId(activeOrderId)
                : batchActiveOrderDetailService.getDetail(batchExecutionId);
        var view = MesProcessPoolTeamLeaderController.toActiveOrderDetailRespVO(detail);
        if (activeOrderId == null && batchExecutionId != null) releasedCorrections.present(batchExecutionId, view);
        return success(view);
    }

    @GetMapping("/active-order-production-material-lists")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:query')")
    public CommonResult<List<cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.kingdee.MesKingdeeProductionMaterialListRespVO>> getActiveOrderProductionMaterialLists(
            @RequestParam(value = "batchExecutionId", required = false) Long batchExecutionId,
            @RequestParam(value = "activeOrderId", required = false) Long activeOrderId) {
        MesTeamLeaderActiveOrderDetail detail = activeOrderId != null
                ? batchActiveOrderDetailService.getDetailByActiveOrderId(activeOrderId)
                : batchActiveOrderDetailService.getDetail(batchExecutionId);
        return success(productionMaterialService.getListForValidatedDetail(detail));
    }

    @GetMapping("/audit/page")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:query')")
    public CommonResult<PageResult<GxpAuditEventRespVO>> auditPage(
            @Valid GxpAuditEventPageReqVO reqVO,
            @RequestParam(value = "batchExecutionId", required = false) Long batchExecutionId,
            @RequestParam(value = "activeOrderId", required = false) Long activeOrderId) {
        MesTeamLeaderActiveOrderDetail detail = activeOrderId != null
                ? batchActiveOrderDetailService.getDetailByActiveOrderId(activeOrderId)
                : batchActiveOrderDetailService.getDetail(batchExecutionId);
        return success(MesGxpAuditControllerSupport.toPage(gxpAuditQueryService.page(
                MesGxpAuditControllerSupport.toQuery(reqVO, "ACTIVE_ORDER", detail.getActiveOrderId()))));
    }

    @GetMapping("/audit/get")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:query')")
    public CommonResult<GxpAuditEventRespVO> auditGet(
            @RequestParam(value = "batchExecutionId", required = false) Long batchExecutionId,
            @RequestParam("eventId") Long eventId,
            @RequestParam(value = "activeOrderId", required = false) Long activeOrderId) {
        MesTeamLeaderActiveOrderDetail detail = activeOrderId != null
                ? batchActiveOrderDetailService.getDetailByActiveOrderId(activeOrderId)
                : batchActiveOrderDetailService.getDetail(batchExecutionId);
        var event = gxpAuditQueryService.get(eventId);
        if (event == null) {
            return success(null);
        }
        var relations = gxpAuditQueryService.listRelations(eventId);
        if (!MesGxpAuditControllerSupport.containsRelation(
                relations, "ACTIVE_ORDER", detail.getActiveOrderId())) {
            return success(null);
        }
        return success(MesGxpAuditControllerSupport.toResponse(event, relations));
    }

    @GetMapping("/workbench")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:query')")
    public CommonResult<EdhrBatchWorkbenchRespVO> getWorkbench(@RequestParam("id") Long id) {
        return success(batchWorkbenchService.getWorkbench(id));
    }

    @GetMapping("/work-order-route-options")
    @PreAuthorize("@ss.hasAnyPermissions('mes:pro-edhr-batch-execution:create', 'mes:pro-edhr-batch-execution:query')")
    public CommonResult<List<EdhrBatchExecutionRouteOptionRespVO>> listRouteOptionsByWorkOrder(
            @RequestParam("workOrderId") Long workOrderId) {
        return success(batchExecutionService.listRouteOptionsByWorkOrder(workOrderId));
    }

    @PostMapping("/open-or-create")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:create')")
    public CommonResult<EdhrBatchExecutionRespVO> openOrCreate(@Valid @RequestBody EdhrBatchExecutionOpenOrCreateReqVO reqVO) {
        return success(batchExecutionService.openOrCreate(reqVO));
    }

    @PostMapping("/reexecute-rejected-batch")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:create')")
    public CommonResult<EdhrBatchExecutionRespVO> reexecuteRejectedBatch(
            @Valid @RequestBody EdhrBatchExecutionReexecuteReqVO reqVO) {
        return success(batchExecutionService.reexecuteRejectedBatch(reqVO));
    }

    @PostMapping("/local-state-sample")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:create')")
    public CommonResult<EdhrLocalStateSampleRespVO> createLocalStateSample(
            @Valid @RequestBody EdhrLocalStateSampleReqVO reqVO) {
        return success(localStateSampleService.createLocalStateSample(reqVO));
    }

    @PostMapping("/simulation/stage4/dossier-upload")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:update')")
    public CommonResult<MesStage4DossierUploadSimulationResult> simulateStage4DossierUpload(
            @Valid @RequestBody EdhrStage4DossierUploadSimulationReqVO reqVO) {
        return success(stage4DossierUploadSimulationService.simulate(
                        new MesStage4DossierUploadSimulationCommand()
                                .setActorUserId(SecurityFrameworkUtils.getLoginUserId())
                        .setInputMode(reqVO.getInputMode())
                        .setSimulationRunId(reqVO.getSimulationRunId())
                        .setBatchExecutionId(reqVO.getBatchExecutionId())
                        .setStage2_5SimulationRunId(reqVO.getStage2_5SimulationRunId())));
    }

    @PostMapping("/simulation/stage5/final-release")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:update')")
    public CommonResult<MesStage5FinalReleaseSimulationResult> simulateStage5FinalRelease(
            @Valid @RequestBody EdhrStage5FinalReleaseSimulationReqVO reqVO) {
        return success(stage5FinalReleaseSimulationService.prepare(
                        new MesStage5FinalReleaseSimulationCommand()
                                .setActorUserId(SecurityFrameworkUtils.getLoginUserId())
                                .setSimulationRunId(reqVO.getSimulationRunId())
                                .setBatchExecutionId(reqVO.getBatchExecutionId())
                                .setStage4SimulationRunId(reqVO.getStage4SimulationRunId())
                                .setPreviousSimulationRunId(reqVO.getPreviousSimulationRunId())));
    }

    @GetMapping("/simulation/stage5/release-snapshot")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:query')")
    public CommonResult<java.util.Map<String, Object>> getStage5ReleaseSnapshot(
            @RequestParam("simulationRunId") String simulationRunId,
            @RequestParam(value = "batchExecutionId", required = false) Long batchExecutionId) {
        return success(stage5FinalReleaseSimulationService.getReleaseSnapshot(simulationRunId, batchExecutionId));
    }

    @PostMapping("/task/open")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:update')")
    public CommonResult<EdhrBatchExecutionTaskOpenRespVO> openTask(@Valid @RequestBody EdhrBatchExecutionTaskOpenReqVO reqVO) {
        return success(batchExecutionService.openTask(reqVO));
    }

    @GetMapping("/task/preview")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:query')")
    public CommonResult<EdhrBatchExecutionTaskPreviewRespVO> previewTask(
            @RequestParam("batchExecutionId") Long batchExecutionId,
            @RequestParam("taskId") Long taskId) {
        return success(batchExecutionService.previewTask(batchExecutionId, taskId));
    }

    @PostMapping("/task/special-node/skip")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:update')")
    public CommonResult<EdhrBatchExecutionRespVO> skipSpecialNode(
            @Valid @RequestBody EdhrBatchExecutionSpecialNodeSkipReqVO reqVO) {
        return success(batchExecutionService.skipSpecialNode(reqVO.getTaskId(), reqVO.getReason(), reqVO.getPassword(),
                toServiceAttachments(reqVO.getAttachments())));
    }

    @PostMapping("/task/special-node/complete")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:update')")
    public CommonResult<?> completeSpecialNode(
            @Valid @RequestBody EdhrBatchExecutionSpecialNodeCompleteReqVO reqVO) {
        if (reqVO.getExpectedVersion() != null || reqVO.getIdempotencyKey() != null) {
            return success(productionReleaseReportService.complete(
                    SecurityFrameworkUtils.getLoginUserId(),
                    new MesProductionReleaseReportNodeCompleteCommand()
                            .setBatchTaskId(reqVO.getTaskId())
                            .setExpectedVersion(reqVO.getExpectedVersion())
                            .setIdempotencyKey(reqVO.getIdempotencyKey())
                            .setSterilizationBatchNo(reqVO.getSterilizationBatchNo())
                            .setAttachments(toServiceAttachments(reqVO.getAttachments()))));
        }
        return success(batchExecutionService.completeSpecialNode(reqVO.getTaskId(), reqVO.getSterilizationBatchNo(),
                toServiceAttachments(reqVO.getAttachments())));
    }

    @PostMapping("/task/special-node/attachment/prepare-upload")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:update')")
    public CommonResult<?> prepareSpecialNodeAttachmentUpload(
            @Valid EdhrBatchExecutionSpecialNodeAttachmentPrepareUploadReqVO reqVO,
            @RequestPart("file") MultipartFile file) throws IOException {
        if (reqVO.getExpectedVersion() != null || reqVO.getIdempotencyKey() != null) {
            MesProductionReleaseReportAttachmentPrepareResult result =
                    productionReleaseReportService.prepareAttachment(
                            SecurityFrameworkUtils.getLoginUserId(),
                            new MesProductionReleaseReportAttachmentPrepareCommand()
                                    .setBatchTaskId(reqVO.getTaskId())
                                    .setExpectedVersion(reqVO.getExpectedVersion())
                                    .setIdempotencyKey(reqVO.getIdempotencyKey())
                                    .setFileName(file.getOriginalFilename())
                                    .setContentType(file.getContentType())
                                    .setContent(file.getBytes()));
            return success(result);
        }
        MesProEdhrSpecialNodeAttachmentPrepareUploadResult result =
                batchExecutionService.prepareSpecialNodeAttachmentUpload(
                        new MesProEdhrSpecialNodeAttachmentPrepareUploadCommand()
                                .setTaskId(reqVO.getTaskId())
                                .setFileName(file.getOriginalFilename())
                                .setContentType(file.getContentType())
                                .setContent(file.getBytes()));
        return success(toResp(result));
    }

    @PostMapping("/task/special-node/attachment/delete-pending")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:update')")
    public CommonResult<Boolean> deletePendingSpecialNodeAttachment(
            @Valid @RequestBody EdhrBatchExecutionSpecialNodeAttachmentDeletePendingReqVO reqVO) {
        batchExecutionService.deletePendingSpecialNodeAttachment(reqVO.getTaskId(),
                toServiceAttachment(reqVO.getAttachment()), reqVO.getReason());
        return success(true);
    }

    @PostMapping("/task/special-node/attachment/save-pending")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:update')")
    public CommonResult<EdhrBatchExecutionRespVO> savePendingSpecialNodeAttachments(
            @Valid @RequestBody EdhrBatchExecutionSpecialNodeAttachmentSavePendingReqVO reqVO) {
        return success(batchExecutionService.savePendingSpecialNodeAttachments(reqVO.getBatchExecutionId(), reqVO.getReason()));
    }

    @PostMapping("/sync-status")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:update')")
    public CommonResult<EdhrBatchExecutionRespVO> syncStatus(@RequestParam("id") Long id) {
        return success(batchExecutionService.syncStatus(id));
    }

    @GetMapping("/review-timeline")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:query')")
    public CommonResult<EdhrBatchExecutionReviewTimelineRespVO> reviewTimeline(@RequestParam("id") Long id) {
        return success(batchExecutionService.getReviewTimeline(id));
    }

    @GetMapping("/traceability")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:query')")
    public CommonResult<MesProEdhrBatchTraceabilityRespVO> traceability(
            @RequestParam("batchExecutionId") Long batchExecutionId) {
        return success(batchTraceabilityService.getTraceability(batchExecutionId));
    }

    @GetMapping("/traceability/manifest")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:query')")
    public CommonResult<MesProEdhrBatchTraceabilityRespVO> traceabilityManifest(
            @RequestParam("batchExecutionId") Long batchExecutionId) {
        return success(batchTraceabilityService.getTraceability(batchExecutionId));
    }

    @GetMapping("/traceability/source-precheck")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:query')")
    public CommonResult<MesProEdhrBatchTraceSourcePrecheckRespVO> sourcePrecheck(
            @RequestParam("batchExecutionId") Long batchExecutionId,
            @RequestParam("originLinkId") Long originLinkId,
            @RequestParam(value = "expectedTraceLinkHash", required = false) String expectedTraceLinkHash,
            @RequestParam(value = "expectedSourceSnapshotHash", required = false) String expectedSourceSnapshotHash,
            @RequestParam(value = "expectedSourceVersion", required = false) Integer expectedSourceVersion) {
        return success(batchTraceabilityService.resolveSourcePrecheck(
                new MesProEdhrBatchTraceSourcePrecheckCommand()
                        .setBatchExecutionId(batchExecutionId)
                        .setOriginLinkId(originLinkId)
                        .setExpectedTraceLinkHash(expectedTraceLinkHash)
                        .setExpectedSourceSnapshotHash(expectedSourceSnapshotHash)
                        .setExpectedSourceVersion(expectedSourceVersion)));
    }

    @GetMapping("/traceability/list")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:query')")
    public CommonResult<List<MesProEdhrBatchTraceabilityRespVO>> traceabilityList(
            @RequestParam(value = "activeOrderId", required = false) Long activeOrderId,
            @RequestParam(value = "workOrderId", required = false) Long workOrderId,
            @RequestParam(value = "pickListId", required = false) Long pickListId,
            @RequestParam(value = "releaseApplicationId", required = false) Long releaseApplicationId,
            @RequestParam(value = "entryType", required = false) String entryType) {
        return success(batchTraceabilityService.listTraceability(activeOrderId, workOrderId, pickListId,
                releaseApplicationId, entryType));
    }

    @PostMapping("/traceability/capture")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:trace-capture')")
    public CommonResult<MesProEdhrBatchTraceabilityRespVO> captureTraceability(
            @Valid @RequestBody MesProEdhrBatchTraceCaptureReqVO reqVO) {
        reqVO.setCapturedBy(SecurityFrameworkUtils.getLoginUserId());
        return success(batchTraceabilityService.capture(reqVO));
    }

    @PostMapping("/traceability/tx-c")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:trace-capture')")
    public CommonResult<cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchTraceTxCResult> produceTxC(
            @Valid @RequestBody MesProEdhrBatchTraceTxCReqVO reqVO) {
        reqVO.setCapturedBy(SecurityFrameworkUtils.getLoginUserId());
        return success(batchTraceTxCProducer.produce(reqVO));
    }

    @PostMapping("/traceability/release-decision")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:trace-capture')")
    public CommonResult<MesProEdhrBatchTraceabilityRespVO> appendReleaseDecisionTrace(
            @Valid @RequestBody MesProEdhrBatchTraceReleaseDecisionReqVO reqVO) {
        reqVO.setCapturedBy(SecurityFrameworkUtils.getLoginUserId());
        return success(batchTraceabilityService.appendReleaseDecision(reqVO));
    }

    @GetMapping("/rehearsal-readiness")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:query')")
    public CommonResult<MesProEdhrRehearsalReadinessResult> rehearsalReadiness(
            @RequestParam("routeId") Long routeId,
            @RequestParam("executorUserId") Long executorUserId,
            @RequestParam("approverUserId") Long approverUserId,
            @RequestParam("archiverUserId") Long archiverUserId) {
        return success(rehearsalReadinessService.check(new MesProEdhrRehearsalReadinessCommand()
                .setRouteId(routeId)
                .setExecutorUserId(executorUserId)
                .setApproverUserId(approverUserId)
                .setArchiverUserId(archiverUserId)));
    }

    @PostMapping("/quality-reject")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:quality-reject')")
    public CommonResult<EdhrBatchExecutionRespVO> qualityReject(@Valid @RequestBody EdhrBatchExecutionQualityRejectReqVO reqVO) {
        return success(batchExecutionService.qualityReject(reqVO));
    }

    private List<MesProEdhrSpecialNodeAttachment> toServiceAttachments(
            List<EdhrBatchExecutionSpecialNodeAttachmentVO> attachments) {
        if (attachments == null || attachments.isEmpty()) {
            return List.of();
        }
        return attachments.stream()
                .map(this::toServiceAttachment)
                .toList();
    }

    private MesProEdhrSpecialNodeAttachment toServiceAttachment(
            EdhrBatchExecutionSpecialNodeAttachmentVO attachment) {
        return new MesProEdhrSpecialNodeAttachment()
                .setUploadToken(attachment.getUploadToken())
                .setFileId(attachment.getFileId())
                .setFileUrl(attachment.getFileUrl())
                .setStorageConfigId(attachment.getStorageConfigId())
                .setStoragePath(attachment.getStoragePath())
                .setFileName(attachment.getFileName())
                .setContentType(attachment.getContentType())
                .setFileSize(attachment.getFileSize())
                .setSha256(attachment.getSha256())
                .setStorageRetentionJson(attachment.getStorageRetentionJson())
                .setStorageRetentionHash(attachment.getStorageRetentionHash());
    }

    private EdhrBatchExecutionSpecialNodeAttachmentPrepareUploadRespVO toResp(
            MesProEdhrSpecialNodeAttachmentPrepareUploadResult result) {
        return new EdhrBatchExecutionSpecialNodeAttachmentPrepareUploadRespVO()
                .setUploadToken(result.getUploadToken())
                .setFileId(result.getFileId())
                .setFileUrl(result.getFileUrl())
                .setStorageConfigId(result.getStorageConfigId())
                .setStoragePath(result.getStoragePath())
                .setFileName(result.getFileName())
                .setContentType(result.getContentType())
                .setFileSize(result.getFileSize())
                .setSha256(result.getSha256())
                .setStorageRetentionJson(result.getStorageRetentionJson())
                .setStorageRetentionHash(result.getStorageRetentionHash());
    }

}
