package cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderInternalSubmissionPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderInternalSubmissionPageRespVO;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.system.controller.admin.gxpaudit.vo.GxpAuditEventPageReqVO;
import cn.iocoder.yudao.module.system.controller.admin.gxpaudit.vo.GxpAuditEventRespVO;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditQueryService;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamDeviceSaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamDeviceRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamDeviceStatusUpdateReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamDefectReasonSaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamEmployeeDisplayNameUpdateReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamEmployeeProfileSaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamEmployeeStatusUpdateReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamFormalEmployeeLinkReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamFormalUserCandidateRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamMaintenanceAuditRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesProductionExecutionTraceRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesPqcLeaderPersonnelLinkReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesPqcLeaderPersonnelRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesPqcLeaderPersonnelStatusUpdateReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderAddReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderAddRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderCandidateRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderMoveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderDetailRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderRebuildPreviewRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderRebuildReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderRebuildResultRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderVersionUpgradePreviewRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderVersionUpgradeSubmitReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderVersionUpgradeSubmitRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderSimulationReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderSimulationRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderSimulationCopyReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderSimulationCopyRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderTestResetRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesStage6IdiSimulationReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesStage6IdiSimulationRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesStage2_5BackfillBatchExecutionSimulationReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesStage2_5BackfillBatchExecutionSimulationRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesStage1ActiveOrderCompleteSimulationReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesStage1ActiveOrderCompleteSimulationRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderCompletionReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderCompletionRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderRemoveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderDataCleanupExecuteReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderDataCleanupPreviewRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderDataCleanupResultRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderReleaseApplyReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderReleaseApplyRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderReleaseWithdrawReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderTransferTraceRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderVoidedActiveOrderPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderAllocationTraceRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderBatchRecordTraceRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderOrderProcessTraceRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderProductionReportApproveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderReportAllocationAuditRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderReportAllocationSnapshotRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderSubmissionPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderSubmissionReviewReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamProcessDefectReasonSaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamProductionEmployeeRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamTemporaryEmployeeCreateReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamTemporarySignaturePasswordResetReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamTemporarySignaturePinResetReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesWorkOrderAbnormalReportReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.gxpaudit.MesGxpAuditControllerSupport;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelineDetailRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelineEventRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderTransferTraceDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamEmployeeProfileDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamMaintenanceAuditDO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDefectReasonCatalogService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDefectReasonSaveReqBO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesActiveOrderTransferTraceService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPqcLeaderPersonnelBO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPqcLeaderPersonnelLinkReqBO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPqcLeaderPersonnelService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPqcLeaderPersonnelStatusUpdateReqBO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamEmployeeDisplayNameUpdateReqBO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamEmployeeStatusUpdateReqBO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamFormalEmployeeLinkReqBO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamFormalUserCandidateBO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderAddReqBO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderAddResult;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCandidateBO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderMoveReqBO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderRebuildPreview;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderRebuildReqBO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderRebuildResult;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderSimulationResult;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderSimulationCopyResult;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderTestResetResult;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderDataCleanupPreview;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderDataCleanupResult;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderSimulationService;
import cn.iocoder.yudao.module.mes.service.pro.simulation.stage6.MesStage6IdiSimulationCommand;
import cn.iocoder.yudao.module.mes.service.pro.simulation.stage6.MesStage6IdiSimulationResult;
import cn.iocoder.yudao.module.mes.service.pro.simulation.stage6.MesStage6IdiSimulationService;
import cn.iocoder.yudao.module.mes.service.pro.simulation.stage2_5.MesStage2_5BackfillBatchExecutionSimulationCommand;
import cn.iocoder.yudao.module.mes.service.pro.simulation.stage2_5.MesStage2_5BackfillBatchExecutionSimulationResult;
import cn.iocoder.yudao.module.mes.service.pro.simulation.stage2_5.MesStage2_5BackfillBatchExecutionSimulationService;
import cn.iocoder.yudao.module.mes.service.pro.simulation.stage1.MesStage1ActiveOrderCompleteSimulationCommand;
import cn.iocoder.yudao.module.mes.service.pro.simulation.stage1.MesStage1ActiveOrderCompleteSimulationResult;
import cn.iocoder.yudao.module.mes.service.pro.simulation.stage1.MesStage1ActiveOrderCompleteSimulationService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionCommand;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionResult;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderRemoveReqBO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderDetail;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderDetailService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesActiveOrderCompletionWithdrawalService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseApplicationResult;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseApplicationService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseApplyCommand;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderRow;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesActiveOrderUpdate;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.summary.ActiveOrderSummaryReader;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderVersionUpgradePreview;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderVersionUpgradeService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderVersionUpgradeSubmitCommand;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderVersionUpgradeSubmitResult;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderVersionUpgradeVersionLine;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowExceptionAdvice;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowFailureRespVO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderReportConfirmationReqBO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderReportConfirmationService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesReportAllocationCommandService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesReportAllocationSaveCommand;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesReportAllocationSnapshot;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesReportAllocationSnapshotLine;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationAdjustmentAuditDO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderRuntimeConfigService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderSubmissionReviewReqBO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderSubmissionReviewService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderTraceService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderWorkbenchService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamTempSignaturePasswordResetReqBO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamTemporaryEmployeeCreateReqBO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesWorkOrderAbnormalReportService;
import cn.iocoder.yudao.module.signature.service.SignatureBusinessTime;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOrderExceptionView;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionFileService;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - MES 工序池班组长工作台")
@RestController
@RequestMapping("/mes/pro/process-pool/team-leader")
@Validated
public class MesProcessPoolTeamLeaderController {

    private final MesTeamLeaderWorkbenchService workbenchService;
    @jakarta.annotation.Resource
    private MesPqcInspectionFileService inspectionFiles;
    private final MesTeamLeaderSubmissionReviewService submissionReviewService;
    private final MesWorkOrderAbnormalReportService abnormalReportService;
    private final MesDefectReasonCatalogService defectReasonCatalogService;
    @jakarta.annotation.Resource
    private ActiveOrderSummaryReader orderSummaries;
    @jakarta.annotation.Resource
    private MesActiveOrderCompletionWithdrawalService completionWithdrawalService;
    private final MesTeamLeaderActiveOrderService activeOrderService;
    private final MesTeamLeaderActiveOrderVersionUpgradeService activeOrderVersionUpgradeService;
    private final MesTeamLeaderActiveOrderDetailService activeOrderDetailService;
    private final MesReportAllocationCommandService reportAllocationService;
    private final MesTeamLeaderRuntimeConfigService runtimeConfigService;
    private final MesPqcLeaderPersonnelService pqcPersonnelService;
    private final MesTeamLeaderTraceService traceService;
    private final MesActiveOrderTransferTraceService activeOrderTransferTraceService;
    private final MesTeamLeaderActiveOrderReleaseApplicationService releaseApplicationService;
    private final MesTeamLeaderActiveOrderSimulationService activeOrderSimulationService;
    private final MesTeamLeaderActiveOrderCompletionService activeOrderCompletionService;
    private final MesStage6IdiSimulationService stage6IdiSimulationService;
    private final MesStage2_5BackfillBatchExecutionSimulationService stage2_5SimulationService;
    private final MesStage1ActiveOrderCompleteSimulationService stage1SimulationService;
    private final GxpAuditQueryService gxpAuditQueryService;

    public MesProcessPoolTeamLeaderController(MesTeamLeaderWorkbenchService workbenchService,
                                              MesTeamLeaderSubmissionReviewService submissionReviewService,
                                              MesWorkOrderAbnormalReportService abnormalReportService,
                                              MesDefectReasonCatalogService defectReasonCatalogService,
                                              MesTeamLeaderActiveOrderService activeOrderService,
                                              MesTeamLeaderActiveOrderVersionUpgradeService activeOrderVersionUpgradeService,
                                              MesTeamLeaderActiveOrderDetailService activeOrderDetailService,
                                              MesReportAllocationCommandService reportAllocationService,
                                              MesTeamLeaderRuntimeConfigService runtimeConfigService,
                                              MesPqcLeaderPersonnelService pqcPersonnelService,
                                              MesTeamLeaderTraceService traceService,
                                              MesActiveOrderTransferTraceService activeOrderTransferTraceService,
                                              MesTeamLeaderActiveOrderReleaseApplicationService releaseApplicationService,
                                              MesTeamLeaderActiveOrderSimulationService activeOrderSimulationService,
                                              MesTeamLeaderActiveOrderCompletionService activeOrderCompletionService,
                                              MesStage6IdiSimulationService stage6IdiSimulationService,
                                              MesStage2_5BackfillBatchExecutionSimulationService stage2_5SimulationService,
                                              MesStage1ActiveOrderCompleteSimulationService stage1SimulationService,
                                              GxpAuditQueryService gxpAuditQueryService) {
        this.workbenchService = workbenchService;
        this.submissionReviewService = submissionReviewService;
        this.abnormalReportService = abnormalReportService;
        this.defectReasonCatalogService = defectReasonCatalogService;
        this.activeOrderService = activeOrderService;
        this.activeOrderVersionUpgradeService = activeOrderVersionUpgradeService;
        this.activeOrderDetailService = activeOrderDetailService;
        this.reportAllocationService = reportAllocationService;
        this.runtimeConfigService = runtimeConfigService;
        this.pqcPersonnelService = pqcPersonnelService;
        this.traceService = traceService;
        this.activeOrderTransferTraceService = activeOrderTransferTraceService;
        this.releaseApplicationService = releaseApplicationService;
        this.activeOrderSimulationService = activeOrderSimulationService;
        this.activeOrderCompletionService = activeOrderCompletionService;
        this.stage6IdiSimulationService = stage6IdiSimulationService;
        this.stage2_5SimulationService = stage2_5SimulationService;
        this.stage1SimulationService = stage1SimulationService;
        this.gxpAuditQueryService = gxpAuditQueryService;
    }

    @ExceptionHandler(MesReleaseFlowBlockerException.class)
    public CommonResult<MesReleaseFlowFailureRespVO> handleReleaseFlowBlocker(
            MesReleaseFlowBlockerException exception) {
        return MesReleaseFlowExceptionAdvice.toResult(exception);
    }

    @GetMapping("/submission/page")
    @Operation(summary = "分页查询班组长负责员工的工序池提交")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:query')")
    public CommonResult<PageResult<ProcessPoolTimelineEventRespVO>> getSubmissionPage(
            @Valid MesTeamLeaderSubmissionPageReqVO pageReqVO) {
        return success(workbenchService.getSubmissionPage(SecurityFrameworkUtils.getLoginUserId(),
                pageReqVO.getLeaderType(), pageReqVO));
    }

    @GetMapping("/submission/internal-page")
    @Operation(summary = "分页查询生产班长授权工序内所有员工的内部计件报工")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:query')")
    public CommonResult<MesTeamLeaderInternalSubmissionPageRespVO> getInternalSubmissionPage(
            @Valid MesTeamLeaderInternalSubmissionPageReqVO page) {
        return success(workbenchService.getInternalSubmissionPage(SecurityFrameworkUtils.getLoginUserId(), page));
    }

    @GetMapping("/submission/pqc-order-page")
    @Operation(summary = "分页查询当前PQC组长可审查的订单")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:query')")
    public CommonResult<PageResult<cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesPqcReviewOrderRespVO>> getPqcReviewOrderPage(
            @Valid cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesPqcReviewOrderPageReqVO reqVO) {
        return success(workbenchService.getPqcReviewOrderPage(SecurityFrameworkUtils.getLoginUserId(), reqVO));
    }

    @GetMapping("/submission/detail")
    @Operation(summary = "查询班组长负责员工的提交详情")
    @Parameter(name = "id", description = "工序池提交事件编号", required = true)
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:query')")
    public CommonResult<ProcessPoolTimelineDetailRespVO> getSubmissionDetail(@RequestParam("id") Long id,
                                                                             @RequestParam("leaderType") String leaderType) {
        return success(workbenchService.getSubmissionDetail(SecurityFrameworkUtils.getLoginUserId(), leaderType, id));
    }

    @GetMapping("/submission/pqc-process-detail")
    @Operation(summary = "按活跃订单和检验工序查询组长可查看的PQC项目")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:query')")
    public CommonResult<ProcessPoolTimelineDetailRespVO> getPqcProcessDetail(
            @RequestParam("id") Long id, @RequestParam("history") boolean history) {
        var detail = workbenchService.getPqcProcessDetail(SecurityFrameworkUtils.getLoginUserId(), id, history);
        return success(detail.setInspectionFiles(inspectionFiles.leaderLinks(detail)));
    }

    @org.springframework.web.bind.annotation.DeleteMapping("/submission/delete-orphan")
    @Operation(summary = "删除没有对应活跃订单的生产报工记录")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:review')")
    public CommonResult<Boolean> deleteOrphanSubmission(@RequestParam("id") Long id) {
        workbenchService.deleteOrphanSubmission(SecurityFrameworkUtils.getLoginUserId(), id);
        return success(true);
    }

    @PostMapping("/submission/review")
    @Operation(summary = "复核班组负责员工提交")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:review')")
    public CommonResult<Long> reviewSubmission(@Valid @RequestBody MesTeamLeaderSubmissionReviewReqVO reqVO) {
        return success(submissionReviewService.reviewSubmission(MesTeamLeaderSubmissionReviewReqBO.builder()
                .eventId(reqVO.getEventId())
                .leaderUserId(SecurityFrameworkUtils.getLoginUserId())
                .leaderType(reqVO.getLeaderType())
                .expectedReviews(reqVO.getExpectedReviews())
                .expectedReview(reqVO.getExpectedReview())
                .reviewStatus(reqVO.getReviewStatus())
                .reviewRemark(reqVO.getReviewRemark())
                .signaturePassword(reqVO.getSignaturePassword())
                .build()));
    }

    public record CloseWrongEmployeeReturnRequest(
            @jakarta.validation.constraints.NotNull Long eventId,
            @jakarta.validation.constraints.NotNull cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesSubmissionReviewExpectedContext expectedReview,
            @jakarta.validation.constraints.NotBlank String signaturePassword) {}

    @PostMapping("/submission/close-wrong-employee-return")
    @Operation(summary = "原生产组长签名结束选错员工的报工整改")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:review')")
    public CommonResult<Boolean> closeWrongEmployeeReturn(@Valid @RequestBody CloseWrongEmployeeReturnRequest request) {
        reportAllocationService.closeWrongEmployeeReturn(request.eventId(), SecurityFrameworkUtils.getLoginUserId(),
                request.expectedReview(), request.signaturePassword());
        return success(true);
    }

    @PostMapping("/work-order/abnormal/report")
    @Operation(summary = "标记并上报生产工单异常")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:abnormal')")
    public CommonResult<Long> markAndReportWorkOrderAbnormal(@Valid @RequestBody MesWorkOrderAbnormalReportReqVO reqVO) {
        return success(abnormalReportService.markAndReport(
                cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesWorkOrderAbnormalReportReqBO.builder()
                .activeOrderId(reqVO.getActiveOrderId())
                .markerUserId(SecurityFrameworkUtils.getLoginUserId())
                .abnormalDescription(reqVO.getAbnormalDescription())
                .build()));
    }

    @PostMapping("/defect-reason/create")
    @Operation(summary = "新增班组不良原因")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<Long> createDefectReason(@Valid @RequestBody MesTeamDefectReasonSaveReqVO reqVO) {
        return success(defectReasonCatalogService.createReason(MesDefectReasonSaveReqBO.builder()
                .leaderUserId(SecurityFrameworkUtils.getLoginUserId())
                .routeProcessId(reqVO.getRouteProcessId())
                .processId(reqVO.getProcessId())
                .reasonType(reqVO.getReasonType())
                .reasonCode(reqVO.getReasonCode())
                .reasonName(reqVO.getReasonName())
                .build()));
    }

    @PostMapping("/active-order/add")
    @Operation(summary = "加入生产组长活跃订单")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<MesTeamLeaderActiveOrderAddRespVO> addActiveOrder(
            @Valid @RequestBody MesTeamLeaderActiveOrderAddReqVO reqVO) {
        MesTeamLeaderActiveOrderAddResult result = activeOrderService.addActiveOrder(
                MesTeamLeaderActiveOrderAddReqBO.builder()
                .leaderUserId(SecurityFrameworkUtils.getLoginUserId())
                .workOrderId(reqVO.getWorkOrderId())
                .materialSelections(reqVO.getMaterialSelections())
                .idempotencyKey("ACTIVE_ORDER_ADD:" + SecurityFrameworkUtils.getLoginUserId()
                        + ":" + reqVO.getWorkOrderId())
                .build());
        return success(new MesTeamLeaderActiveOrderAddRespVO()
                .setActiveOrderId(String.valueOf(result.getActiveOrderId()))
                .setAction(result.getAction())
                .setWorkOrderId(String.valueOf(result.getWorkOrderId())));
    }

    @PostMapping("/active-order/simulation/test-reset")
    @Operation(summary = "重置固定活跃订单测试数据并重新加入")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<MesTeamLeaderActiveOrderTestResetRespVO> resetFixedSimulationActiveOrder() {
        MesTeamLeaderActiveOrderTestResetResult result = activeOrderService
                .resetFixedSimulationActiveOrder(SecurityFrameworkUtils.getLoginUserId());
        return success(new MesTeamLeaderActiveOrderTestResetRespVO()
                .setWorkOrderCode(result.getWorkOrderCode())
                .setWorkOrderId(result.getWorkOrderId())
                .setPreviousActiveOrderCount(result.getPreviousActiveOrderCount())
                .setActiveOrderId(result.getActiveOrderId())
                .setAction(result.getAction())
                .setDeletedEventCount(result.getDeletedEventCount())
                .setDeletedBatchExecutionCount(result.getDeletedBatchExecutionCount())
                .setDeletedRecordExecutionCount(result.getDeletedRecordExecutionCount()));
    }

    @PutMapping("/active-order/remove")
    @Operation(summary = "移除生产组长活跃订单")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<Boolean> removeActiveOrder(@Valid @RequestBody MesTeamLeaderActiveOrderRemoveReqVO reqVO) {
        activeOrderService.removeActiveOrder(MesTeamLeaderActiveOrderRemoveReqBO.builder()
                .leaderUserId(SecurityFrameworkUtils.getLoginUserId())
                .activeOrderId(reqVO.getActiveOrderId())
                .build());
        return success(Boolean.TRUE);
    }

    @GetMapping("/active-order/data-cleanup/preview")
    @Operation(summary = "预检生产组长运行数据清理范围")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<MesTeamLeaderDataCleanupPreviewRespVO> previewDataCleanup() {
        MesTeamLeaderDataCleanupPreview preview = activeOrderService.previewDataCleanup(
                SecurityFrameworkUtils.getLoginUserId());
        return success(new MesTeamLeaderDataCleanupPreviewRespVO()
                .setLeaderUserId(preview.getLeaderUserId())
                .setOrderIds(preview.getOrderIds())
                .setOrderVersions(preview.getOrderVersions())
                .setWorkOrderIds(preview.getWorkOrderIds())
                .setBatchExecutionIds(preview.getBatchExecutionIds())
                .setActiveOrderCount(preview.getActiveOrderCount())
                .setReportEventCount(preview.getReportEventCount())
                .setBatchExecutionCount(preview.getBatchExecutionCount())
                .setReleaseApplicationCount(preview.getReleaseApplicationCount())
                .setReleaseTransactionCount(preview.getReleaseTransactionCount()));
    }

    @PostMapping("/active-order/data-cleanup/execute")
    @Operation(summary = "执行生产组长运行数据清理")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<MesTeamLeaderDataCleanupResultRespVO> executeDataCleanup(
            @Valid @RequestBody MesTeamLeaderDataCleanupExecuteReqVO reqVO) {
        if (!Boolean.TRUE.equals(reqVO.getConfirm())) {
            throw new IllegalArgumentException("必须确认清理全部生产组长运行数据");
        }
        MesTeamLeaderDataCleanupPreview expectedScope = MesTeamLeaderDataCleanupPreview.builder()
                .orderIds(reqVO.getOrderIds())
                .orderVersions(reqVO.getOrderVersions())
                .build();
        MesTeamLeaderDataCleanupResult result = activeOrderService.executeDataCleanup(
                SecurityFrameworkUtils.getLoginUserId(), expectedScope);
        return success(new MesTeamLeaderDataCleanupResultRespVO()
                .setActiveOrderCount(result.getActiveOrderCount())
                .setReportEventCount(result.getReportEventCount())
                .setBatchExecutionCount(result.getBatchExecutionCount())
                .setBatchRecordExecutionCount(result.getBatchRecordExecutionCount())
                .setReleaseApplicationCount(result.getReleaseApplicationCount())
                .setReleaseTransactionCount(result.getReleaseTransactionCount()));
    }

    @PutMapping("/active-order/move")
    @Operation(summary = "上移或下移生产组长活跃订单")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<Boolean> moveActiveOrder(@Valid @RequestBody MesTeamLeaderActiveOrderMoveReqVO reqVO) {
        activeOrderService.moveActiveOrder(MesTeamLeaderActiveOrderMoveReqBO.builder()
                .leaderUserId(SecurityFrameworkUtils.getLoginUserId())
                .activeOrderId(reqVO.getActiveOrderId())
                .direction(reqVO.getDirection())
                .build());
        return success(Boolean.TRUE);
    }

    @GetMapping("/active-order/rebuild/preview")
    @Operation(summary = "预检生产组长活跃订单重建影响")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<MesTeamLeaderActiveOrderRebuildPreviewRespVO> previewRebuildActiveOrder(
            @RequestParam("activeOrderId") Long activeOrderId) {
        return success(toActiveOrderRebuildPreviewRespVO(activeOrderService.previewRebuildActiveOrder(
                SecurityFrameworkUtils.getLoginUserId(), activeOrderId)));
    }

    @PostMapping("/active-order/update/preview")
    @Operation(summary = "预览在制订单更新影响")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<MesActiveOrderUpdate.Preview> previewUpdate(@Valid @RequestBody MesActiveOrderUpdate.Request request) {
        return success(activeOrderService.previewUpdate(SecurityFrameworkUtils.getLoginUserId(), request));
    }

    @PostMapping("/active-order/update")
    @Operation(summary = "原单更新工艺与检验规程")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<Boolean> updateActiveOrder(@Valid @RequestBody MesActiveOrderUpdate.Request request) {
        activeOrderService.updateActiveOrder(SecurityFrameworkUtils.getLoginUserId(), request);
        return success(true);
    }

    @PostMapping("/active-order/recalculate-output-rules")
    @Operation(summary = "按当前生效路线的任一完成规则重算在制订单，保留原报工和复核")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<Integer> recalculateOutputRules(@RequestParam("activeOrderId") Long activeOrderId,
                                                        @RequestParam("expectedVersion") Integer expectedVersion) {
        return success(activeOrderService.recalculateOutputRules(SecurityFrameworkUtils.getLoginUserId(),
                activeOrderId, expectedVersion));
    }

    @PostMapping("/active-order/rebuild")
    @Operation(summary = "重建生产组长活跃订单生产和 PQC 快照")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<MesTeamLeaderActiveOrderRebuildResultRespVO> rebuildActiveOrder(
            @Valid @RequestBody MesTeamLeaderActiveOrderRebuildReqVO reqVO) {
        MesTeamLeaderActiveOrderRebuildResult result = activeOrderService.rebuildActiveOrder(
                MesTeamLeaderActiveOrderRebuildReqBO.builder()
                        .leaderUserId(SecurityFrameworkUtils.getLoginUserId())
                        .activeOrderId(reqVO.getActiveOrderId())
                        .confirmDeleteHistoricalRuntimeData(reqVO.getConfirmDeleteHistoricalRuntimeData())
                        .build());
        return success(toActiveOrderRebuildResultRespVO(result));
    }

    @GetMapping("/active-order/version-upgrade/preview")
    @Operation(summary = "预览生产组长活跃订单版本升级重启")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:version-upgrade')")
    public CommonResult<MesTeamLeaderActiveOrderVersionUpgradePreviewRespVO> previewActiveOrderVersionUpgrade(
            @RequestParam("activeOrderId") Long activeOrderId) {
        MesTeamLeaderActiveOrderVersionUpgradePreview preview = activeOrderVersionUpgradeService.preview(
                SecurityFrameworkUtils.getLoginUserId(), activeOrderId);
        return success(toActiveOrderVersionUpgradePreviewRespVO(preview));
    }

    @PostMapping("/active-order/version-upgrade/submit")
    @Operation(summary = "提交生产组长活跃订单版本升级重启审批")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:version-upgrade')")
    public CommonResult<MesTeamLeaderActiveOrderVersionUpgradeSubmitRespVO> submitActiveOrderVersionUpgrade(
            @Valid @RequestBody MesTeamLeaderActiveOrderVersionUpgradeSubmitReqVO reqVO) {
        MesTeamLeaderActiveOrderVersionUpgradeSubmitResult result = activeOrderVersionUpgradeService.submit(
                SecurityFrameworkUtils.getLoginUserId(), new MesTeamLeaderActiveOrderVersionUpgradeSubmitCommand()
                        .setActiveOrderId(reqVO.getActiveOrderId())
                        .setIdempotencyKey(reqVO.getIdempotencyKey())
                        .setUpgradeReason(reqVO.getUpgradeReason())
                        .setConfirmRestartFromBeginning(reqVO.getConfirmRestartFromBeginning()));
        return success(toActiveOrderVersionUpgradeSubmitRespVO(result));
    }

    @PostMapping("/active-order/simulate-completion")
    @Operation(summary = "模拟完成生产组长活跃订单生产和 PQC 进度")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<MesTeamLeaderActiveOrderSimulationRespVO> simulateActiveOrderCompletion(
            @Valid @RequestBody MesTeamLeaderActiveOrderSimulationReqVO reqVO) {
        MesTeamLeaderActiveOrderSimulationResult result = activeOrderSimulationService.simulateActiveOrderCompletion(
                SecurityFrameworkUtils.getLoginUserId(), reqVO.getActiveOrderId());
        return success(toActiveOrderSimulationRespVO(result));
    }

    @PostMapping("/active-order/simulation/copy-latest")
    @Operation(summary = "复制为最新版本测试模拟活跃订单")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<MesTeamLeaderActiveOrderSimulationCopyRespVO> copyLatestSimulationActiveOrder(
            @Valid @RequestBody MesTeamLeaderActiveOrderSimulationCopyReqVO reqVO) {
        MesTeamLeaderActiveOrderSimulationCopyResult result = activeOrderService.copyLatestSimulationActiveOrder(
                SecurityFrameworkUtils.getLoginUserId(), reqVO.getSourceActiveOrderId(), reqVO.getSimulationRunId());
        return success(new MesTeamLeaderActiveOrderSimulationCopyRespVO()
                .setActiveOrderId(result.getActiveOrderId())
                .setWorkOrderId(result.getWorkOrderId())
                .setWorkOrderCode(result.getWorkOrderCode())
                .setWorkOrderName(result.getWorkOrderName())
                .setRouteId(result.getRouteId())
                .setRouteVersionId(result.getRouteVersionId())
                .setRouteVersionNo(result.getRouteVersionNo())
                .setQaRegulationVersionId(result.getQaRegulationVersionId())
                .setSimulationRunId(result.getSimulationRunId()));
    }

    @PostMapping("/active-order/simulation/copy-latest/cleanup")
    @Operation(summary = "清理最新版本测试模拟活跃订单")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<Boolean> cleanupLatestSimulationActiveOrder(
            @Valid @RequestBody MesTeamLeaderActiveOrderRemoveReqVO reqVO) {
        activeOrderService.cleanupLatestSimulationActiveOrder(SecurityFrameworkUtils.getLoginUserId(),
                reqVO.getActiveOrderId());
        return success(Boolean.TRUE);
    }

    @PostMapping("/active-order/simulation/stage1")
    @Operation(summary = "独立模拟活跃订单生产/PQC完成并返回 Stage1 快照")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<MesStage1ActiveOrderCompleteSimulationRespVO> simulateStage1(
            @Valid @RequestBody MesStage1ActiveOrderCompleteSimulationReqVO reqVO) {
        MesStage1ActiveOrderCompleteSimulationResult result = stage1SimulationService.simulate(
                MesStage1ActiveOrderCompleteSimulationCommand.validate(
                        reqVO.getSimulationRunId(), reqVO.getActiveOrderId(),
                        SecurityFrameworkUtils.getLoginUserId()));
        return success(new MesStage1ActiveOrderCompleteSimulationRespVO()
                .setSimulationRunId(result.getSimulationRunId())
                .setCleanedSimulationRunId(result.getCleanedSimulationRunId())
                .setActiveOrderId(result.getActiveOrderId())
                .setWorkOrderId(result.getWorkOrderId())
                .setPickListId(result.getPickListId())
                .setProductionSubmitCount(result.getProductionSubmitCount())
                .setProductionReviewCount(result.getProductionReviewCount())
                .setPqcSubmitCount(result.getPqcSubmitCount())
                .setPqcReviewCount(result.getPqcReviewCount())
                .setProductionProgressPercent(result.getProductionProgressPercent())
                .setInspectionProgressPercent(result.getInspectionProgressPercent())
                .setProductionProgress100(result.isProductionProgress100())
                .setInspectionProgress100(result.isInspectionProgress100())
                .setCompletionButtonEnabled(result.isCompletionButtonEnabled())
                .setActiveOrderCompleteSnapshot(result.getActiveOrderCompleteSnapshot()));
    }

    @PostMapping("/active-order/simulation/stage2-5")
    @Operation(summary = "模拟活跃订单完工、三类资料回填并打开真实批次执行")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<MesStage2_5BackfillBatchExecutionSimulationRespVO> simulateStage2_5(
            @Valid @RequestBody MesStage2_5BackfillBatchExecutionSimulationReqVO reqVO) {
        MesStage2_5BackfillBatchExecutionSimulationResult result = stage2_5SimulationService.simulate(
                MesStage2_5BackfillBatchExecutionSimulationCommand.validate(
                        reqVO.getSimulationRunId(), reqVO.getActiveOrderId(), reqVO.getExpectedVersion(),
                        SecurityFrameworkUtils.getLoginUserId())
                        .setSimulationLossReviewKey(reqVO.getSimulationLossReviewKey()));
        return success(new MesStage2_5BackfillBatchExecutionSimulationRespVO()
                .setSimulationRunId(result.getSimulationRunId())
                .setCleanedSimulationRunId(result.getCleanedSimulationRunId())
                .setBatchExecutionId(result.getBatchExecutionId())
                .setBatchExecutionCode(result.getBatchExecutionCode())
                .setCompletionReceiptId(result.getCompletionReceiptId())
                .setDetailPath(result.getDetailPath())
                .setBatchExecutionSnapshot(result.getBatchExecutionSnapshot())
                .setBlockers(result.getBlockers()));
    }

    @PostMapping("/active-order/simulation/stage6-idpr")
    @Operation(summary = "生成 IDPR Stage6 放行后追溯模拟数据")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<MesStage6IdiSimulationRespVO> simulateStage6Idi(
            @Valid @RequestBody MesStage6IdiSimulationReqVO reqVO) {
        MesStage6IdiSimulationResult result = stage6IdiSimulationService.simulate(
                new MesStage6IdiSimulationCommand()
                        .setSimulationRunId(reqVO.getSimulationRunId())
                        .setStage5SimulationRunId(reqVO.getStage5SimulationRunId())
                        .setBatchExecutionId(reqVO.getBatchExecutionId()));
        return success(new MesStage6IdiSimulationRespVO()
                .setSimulationRunId(result.getSimulationRunId())
                .setCleanedSimulationRunId(result.getCleanedSimulationRunId())
                .setWorkOrderId(result.getWorkOrderId())
                .setWorkOrderCode(result.getWorkOrderCode())
                .setActiveOrderId(result.getActiveOrderId())
                .setCompletionReceiptId(result.getCompletionReceiptId())
                .setCompletionStatus(result.getCompletionStatus())
                .setProductionSubmitCount(result.getProductionSubmitCount())
                .setProductionReviewCount(result.getProductionReviewCount())
                .setPqcSubmitCount(result.getPqcSubmitCount())
                .setPqcReviewCount(result.getPqcReviewCount())
                .setReleasePreparationStatus(result.getReleasePreparationStatus())
                .setTraceEntryPath(result.getTraceEntryPath())
                .setBatchExecutionId(result.getBatchExecutionId())
                .setExecutionId(result.getExecutionId())
                .setReleaseTransactionId(result.getReleaseTransactionId())
                .setReleaseDecisionId(result.getReleaseDecisionId())
                .setReleaseReceiptId(result.getReleaseReceiptId())
                .setReleaseSnapshot(result.getReleaseSnapshot())
                .setTraceabilitySnapshot(result.getTraceabilitySnapshot()));
    }

    @GetMapping("/active-order/completion-exceptions")
    @Operation(summary = "查看订单完工异常，已完工订单读取原回执")
    @PreAuthorize("@ss.hasAnyPermissions('mes:pro-process-pool-team-leader:query', 'mes:pro-process-pool-team-leader:maintain', 'mes:pro-process-pool-team-leader:release-apply')")
    public CommonResult<MesOrderExceptionView> completionExceptions(
            @RequestParam("activeOrderId") @jakarta.validation.constraints.Positive Long activeOrderId) {
        return success(activeOrderCompletionService.completionExceptions(SecurityFrameworkUtils.getLoginUserId(), activeOrderId));
    }

    @PostMapping("/active-order/complete")
    @Operation(summary = "完成生产组长活跃订单并统一回填三类资料")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<MesTeamLeaderActiveOrderCompletionRespVO> completeActiveOrder(
            @Valid @RequestBody MesTeamLeaderActiveOrderCompletionReqVO reqVO) {
        MesTeamLeaderActiveOrderCompletionResult result = activeOrderCompletionService.complete(
                SecurityFrameworkUtils.getLoginUserId(), new MesTeamLeaderActiveOrderCompletionCommand()
                        .setConfirmNoReplenishmentInfo(reqVO.getConfirmNoReplenishmentInfo())
                        .setConfirmIncompleteProgress(reqVO.getConfirmIncompleteProgress())
                        .setSimulationLossReviewKey(reqVO.getSimulationLossReviewKey())
                        .setActiveOrderId(reqVO.getActiveOrderId())
                        .setExpectedVersion(reqVO.getExpectedVersion())
                        .setIdempotencyKey(reqVO.getIdempotencyKey()));
        return success(new MesTeamLeaderActiveOrderCompletionRespVO()
                .setActiveOrderId(result.getActiveOrderId())
                .setCompletionReceiptId(result.getCompletionReceiptId())
                .setBatchCode(result.getBatchCode())
                .setRouteId(result.getRouteId())
                .setRouteVersionId(result.getRouteVersionId())
                .setReceiptHash(result.getReceiptHash())
                .setFlow6ReceiptStatus(result.getFlow6ReceiptStatus())
                .setActiveOrderVersion(result.getActiveOrderVersion())
                .setBatchRecordStatus(result.getBatchRecordStatus())
                .setProcessInspectionStatus(result.getProcessInspectionStatus())
                .setLossReportStatus(result.getLossReportStatus())
                .setHasActualLoss(result.getHasActualLoss())
                .setLossQuantity(result.getLossQuantity())
                .setProvisionHandoff(result.getProvisionHandoff()));
    }

    @GetMapping("/active-order/list")
    @Operation(summary = "查询生产组长活跃订单")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:query')")
    public CommonResult<List<MesTeamLeaderActiveOrderRespVO>> getActiveOrderList() {
        return success(orderSummaries.leaderList(SecurityFrameworkUtils.getLoginUserId()).stream()
                .map(MesProcessPoolTeamLeaderController::toActiveOrderRespVO)
                .toList());
    }

    @GetMapping("/active-order/page")
    @Operation(summary = "分页查询生产组长活跃订单，可按交接任务定位指定订单")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:query')")
    public CommonResult<PageResult<MesTeamLeaderActiveOrderRespVO>> getActiveOrderPage(
            @jakarta.validation.Valid cn.iocoder.yudao.framework.common.pojo.PageParam page,
            @RequestParam(value = "activeOrderId", required = false) @jakarta.validation.constraints.Positive Long activeOrderId) {
        var rows = orderSummaries.leaderPage(SecurityFrameworkUtils.getLoginUserId(), page, activeOrderId);
        return success(new PageResult<>(rows.getList().stream()
                .map(MesProcessPoolTeamLeaderController::toActiveOrderRespVO).toList(), rows.getTotal()));
    }

    @GetMapping("/active-order/voided-page")
    @Operation(summary = "分页查询已作废活跃订单")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:query')")
    public CommonResult<PageResult<MesTeamLeaderActiveOrderRespVO>> getVoidedActiveOrderPage(
            MesTeamLeaderVoidedActiveOrderPageReqVO reqVO) {
        PageResult<MesTeamLeaderActiveOrderRow> page =
                activeOrderService.pageVoidedActiveOrders(SecurityFrameworkUtils.getLoginUserId(), reqVO);
        return success(new PageResult<>(
                page.getList().stream()
                        .map(MesProcessPoolTeamLeaderController::toActiveOrderRespVO)
                        .toList(),
                page.getTotal()));
    }

    @GetMapping("/active-order/detail")
    @Operation(summary = "查询生产组长活跃订单逐工序提交详情")
    @PreAuthorize("@ss.hasAnyPermissions('mes:pro-process-pool-team-leader:query', 'mes:pro-in-process-order:query')")
    public CommonResult<MesTeamLeaderActiveOrderDetailRespVO> getActiveOrderDetail(
            @RequestParam("activeOrderId") Long activeOrderId) {
        return success(toActiveOrderDetailRespVO(activeOrderDetailService.getDetail(
                SecurityFrameworkUtils.getLoginUserId(), activeOrderId)));
    }

    @GetMapping("/active-order/audit/page")
    @Operation(summary = "查询活跃订单统一 GxP 审计")
    @PreAuthorize("@ss.hasAnyPermissions('mes:pro-process-pool-team-leader:query', 'mes:pro-in-process-order:query')")
    public CommonResult<PageResult<GxpAuditEventRespVO>> getActiveOrderAuditPage(
            @Valid GxpAuditEventPageReqVO reqVO,
            @RequestParam("activeOrderId") Long activeOrderId) {
        activeOrderDetailService.getDetail(SecurityFrameworkUtils.getLoginUserId(), activeOrderId);
        return success(MesGxpAuditControllerSupport.toPage(gxpAuditQueryService.page(
                MesGxpAuditControllerSupport.toQuery(reqVO, "ACTIVE_ORDER", activeOrderId))));
    }

    @GetMapping("/active-order/audit/get")
    @Operation(summary = "查询活跃订单统一 GxP 审计详情")
    @PreAuthorize("@ss.hasAnyPermissions('mes:pro-process-pool-team-leader:query', 'mes:pro-in-process-order:query')")
    public CommonResult<GxpAuditEventRespVO> getActiveOrderAudit(
            @RequestParam("activeOrderId") Long activeOrderId,
            @RequestParam("eventId") Long eventId) {
        activeOrderDetailService.getDetail(SecurityFrameworkUtils.getLoginUserId(), activeOrderId);
        var event = gxpAuditQueryService.get(eventId);
        if (event == null) {
            return success(null);
        }
        var relations = gxpAuditQueryService.listRelations(eventId);
        if (!MesGxpAuditControllerSupport.containsRelation(relations, "ACTIVE_ORDER", activeOrderId)) {
            return success(null);
        }
        return success(MesGxpAuditControllerSupport.toResponse(event, relations));
    }

    @PostMapping("/active-order/release/apply")
    @Operation(summary = "提交PQC生产放行申请")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:release-apply')")
    public CommonResult<MesTeamLeaderActiveOrderReleaseApplyRespVO> applyActiveOrderRelease(
            @Valid @RequestBody MesTeamLeaderActiveOrderReleaseApplyReqVO reqVO) {
        MesTeamLeaderActiveOrderReleaseApplicationResult result = releaseApplicationService.apply(
                SecurityFrameworkUtils.getLoginUserId(),
                new MesTeamLeaderActiveOrderReleaseApplyCommand()
                        .setConfirmNoReplenishmentInfo(reqVO.getConfirmNoReplenishmentInfo())
                        .setConfirmIncompleteProgress(reqVO.getConfirmIncompleteProgress())
                        .setSimulationLossReviewKey(reqVO.getSimulationLossReviewKey())
                        .setActiveOrderId(reqVO.getActiveOrderId())
                        .setIdempotencyKey(reqVO.getIdempotencyKey())
                        .setApplyRemark(reqVO.getApplyRemark()));
        return success(toActiveOrderReleaseApplyRespVO(result));
    }

    @PostMapping("/active-order/release/withdraw")
    @Operation(summary = "撤销检验未完成的完工申请")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:release-apply')")
    public CommonResult<Boolean> withdrawActiveOrderRelease(
            @Valid @RequestBody MesTeamLeaderActiveOrderReleaseWithdrawReqVO request) {
        completionWithdrawalService.withdraw(SecurityFrameworkUtils.getLoginUserId(), request.activeOrderId(),
                request.applicationId(), request.expectedVersion(), request.reason());
        return success(true);
    }

    @PostMapping("/active-order/release/push-generated")
    @Operation(summary = "完成活跃订单并申请生产放行")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:release-apply')")
    public CommonResult<MesTeamLeaderActiveOrderReleaseApplyRespVO> pushGeneratedActiveOrderRelease(
            @Valid @RequestBody MesTeamLeaderActiveOrderReleaseApplyReqVO reqVO) {
        return success(toActiveOrderReleaseApplyRespVO(releaseApplicationService.applyGenerated(
                SecurityFrameworkUtils.getLoginUserId(),
                new MesTeamLeaderActiveOrderReleaseApplyCommand()
                        .setActiveOrderId(reqVO.getActiveOrderId())
                        .setIdempotencyKey(reqVO.getIdempotencyKey())
                        .setApplyRemark(reqVO.getApplyRemark()))));
    }

    @GetMapping("/active-order/release/get")
    @Operation(summary = "查询PQC生产放行申请回执")
    @PreAuthorize("@ss.hasAnyPermissions('mes:pro-process-pool-team-leader:query', 'mes:pro-production-release:query')")
    public CommonResult<MesTeamLeaderActiveOrderReleaseApplyRespVO> getActiveOrderRelease(
            @RequestParam("activeOrderId") Long activeOrderId) {
        return success(toActiveOrderReleaseApplyRespVO(releaseApplicationService.get(
                SecurityFrameworkUtils.getLoginUserId(), activeOrderId)));
    }

    @GetMapping("/active-order/candidates")
    @Operation(summary = "搜索生产组长可加入活跃订单候选")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<List<MesTeamLeaderActiveOrderCandidateRespVO>> searchActiveOrderCandidates(
            @RequestParam("keyword") String keyword) {
        return success(activeOrderService.searchActiveOrderCandidates(SecurityFrameworkUtils.getLoginUserId(), keyword).stream()
                .map(MesProcessPoolTeamLeaderController::toActiveOrderCandidateRespVO)
                .toList());
    }

    @GetMapping("/active-order/transfer-trace")
    @Operation(summary = "只读查询活跃订单调拨/发货/补退料/批次库存追溯")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:query')")
    public CommonResult<List<MesTeamLeaderActiveOrderTransferTraceRespVO>> getActiveOrderTransferTrace(
            @RequestParam("activeOrderId") Long activeOrderId) {
        return success(activeOrderTransferTraceService.listByActiveOrder(activeOrderId).stream()
                .map(MesProcessPoolTeamLeaderController::toActiveOrderTransferTraceRespVO)
                .toList());
    }

    @GetMapping("/submission/allocation/current")
    @Operation(summary = "查询报工共享分配池当前快照")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:query')")
    public CommonResult<MesTeamLeaderReportAllocationSnapshotRespVO> getCurrentReportAllocation(
            @RequestParam("eventId") Long eventId, @RequestParam("leaderType") String leaderType) {
        return success(toReportAllocationSnapshotRespVO(reportAllocationService.getCurrent(eventId,
                SecurityFrameworkUtils.getLoginUserId(), leaderType)));
    }

    @GetMapping("/submission/allocation/audit")
    @Operation(summary = "查询报工分配调整审计")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:query')")
    public CommonResult<List<MesTeamLeaderReportAllocationAuditRespVO>> getReportAllocationAudit(
            @RequestParam("eventId") Long eventId, @RequestParam("leaderType") String leaderType) {
        return success(reportAllocationService.listAudit(eventId, SecurityFrameworkUtils.getLoginUserId(), leaderType)
                .stream().map(MesProcessPoolTeamLeaderController::toReportAllocationAuditRespVO).toList());
    }

    @PostMapping("/submission/approve")
    @Operation(summary = "批准生产报工并保持提交时的生产订单")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:review')")
    public CommonResult<Boolean> approveProductionReport(
            @Valid @RequestBody MesTeamLeaderProductionReportApproveReqVO reqVO) {
        reportAllocationService.save(
                MesReportAllocationSaveCommand.builder().eventId(reqVO.getEventId())
                        .leaderUserId(SecurityFrameworkUtils.getLoginUserId()).leaderType(reqVO.getLeaderType())
                        .expectedVersion(reqVO.getExpectedVersion()).idempotencyKey(reqVO.getIdempotencyKey())
                        .expectedReview(reqVO.getExpectedReview())
                        .allocationMode(MesProcessPoolReportAllocationDO.MODE_FRONTLINE_SELECTED)
                        .directOrderApproval(true).reason(reqVO.getReviewRemark())
                        .signaturePassword(reqVO.getSignaturePassword())
                        .build());
        return success(true);
    }

    @PostMapping("/employee-profile/create")
    @Operation(summary = "新增班组员工档案")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<Long> createEmployeeProfile(@Valid @RequestBody MesTeamEmployeeProfileSaveReqVO reqVO) {
        return success(runtimeConfigService.createEmployee(
                cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamEmployeeProfileSaveReqBO.builder()
                        .leaderUserId(SecurityFrameworkUtils.getLoginUserId())
                        .systemUserId(reqVO.getSystemUserId())
                        .employeeCode(reqVO.getEmployeeCode())
                        .employeeName(reqVO.getEmployeeName())
                        .employeeType(reqVO.getEmployeeType())
                        .build()));
    }

    @GetMapping("/pqc-personnel/list")
    @Operation(summary = "查询当前 PQC 组长关联的检验员")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:query')")
    public CommonResult<List<MesPqcLeaderPersonnelRespVO>> getPqcPersonnelList(
            @RequestParam(value = "enabled", required = false) Boolean enabled) {
        return success(pqcPersonnelService.listPersonnel(SecurityFrameworkUtils.getLoginUserId(), enabled)
                .stream()
                .map(MesProcessPoolTeamLeaderController::toPqcPersonnelRespVO)
                .toList());
    }

    @GetMapping("/pqc-personnel/formal-candidates")
    @Operation(summary = "按姓名搜索拥有 PQC 权限角色的正式检验员候选")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<List<MesTeamFormalUserCandidateRespVO>> searchPqcFormalEmployeeCandidates(
            @RequestParam(value = "keyword", required = false) String keyword) {
        return success(pqcPersonnelService.searchFormalInspectorCandidates(SecurityFrameworkUtils.getLoginUserId(), keyword)
                .stream()
                .map(MesProcessPoolTeamLeaderController::toFormalUserCandidateRespVO)
                .toList());
    }

    @PostMapping("/pqc-personnel/formal/link")
    @Operation(summary = "关联全公司正式用户为当前 PQC 组长检验员")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<Long> linkPqcFormalEmployee(
            @Valid @RequestBody MesPqcLeaderPersonnelLinkReqVO reqVO) {
        return success(pqcPersonnelService.linkFormalInspector(MesPqcLeaderPersonnelLinkReqBO.builder()
                .leaderUserId(SecurityFrameworkUtils.getLoginUserId())
                .systemUserId(reqVO.getSystemUserId())
                .build()));
    }

    @PutMapping("/pqc-personnel/status/update")
    @Operation(summary = "启用或禁用当前 PQC 组长关联的检验员")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<Boolean> updatePqcPersonnelStatus(
            @Valid @RequestBody MesPqcLeaderPersonnelStatusUpdateReqVO reqVO) {
        pqcPersonnelService.updatePersonnelStatus(MesPqcLeaderPersonnelStatusUpdateReqBO.builder()
                .leaderUserId(SecurityFrameworkUtils.getLoginUserId())
                .scopeId(reqVO.getScopeId())
                .enabled(reqVO.getEnabled())
                .build());
        return success(Boolean.TRUE);
    }

    @GetMapping("/employee-profile/list")
    @Operation(summary = "查询当前生产组长关联的生产人员档案")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:query')")
    public CommonResult<List<MesTeamProductionEmployeeRespVO>> getProductionPersonnelList(
            @RequestParam(value = "enabled", required = false) Boolean enabled) {
        return success(runtimeConfigService.listEmployeeProfiles(SecurityFrameworkUtils.getLoginUserId(), enabled)
                .stream()
                .map(MesProcessPoolTeamLeaderController::toProductionEmployeeRespVO)
                .toList());
    }

    @GetMapping("/employee-profile/stale-scopes")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<List<cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderRuntimeConfigService.StaleEmployeeScope>> listStaleEmployeeScopes() {
        return success(runtimeConfigService.listStaleEmployeeScopes(SecurityFrameworkUtils.getLoginUserId()));
    }

    @PutMapping("/employee-profile/stale-scopes/disable")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<Boolean> disableStaleEmployeeScope(@RequestParam("scopeId") Long scopeId) {
        runtimeConfigService.disableStaleEmployeeScope(SecurityFrameworkUtils.getLoginUserId(), scopeId);
        return success(true);
    }

    @GetMapping("/employee-profile/formal-candidates")
    @Operation(summary = "按姓名搜索全量系统正式工")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<List<MesTeamFormalUserCandidateRespVO>> searchFormalEmployeeCandidates(
            @RequestParam("keyword") String keyword) {
        return success(runtimeConfigService.searchFormalUserCandidates(SecurityFrameworkUtils.getLoginUserId(), keyword)
                .stream()
                .map(MesProcessPoolTeamLeaderController::toFormalUserCandidateRespVO)
                .toList());
    }

    @PostMapping("/employee-profile/temporary/create")
    @Operation(summary = "手动新增当前生产组长临时工档案")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<Long> createTemporaryEmployee(
            @Valid @RequestBody MesTeamTemporaryEmployeeCreateReqVO reqVO) {
        return success(runtimeConfigService.createTemporaryEmployee(MesTeamTemporaryEmployeeCreateReqBO.builder()
                .leaderUserId(SecurityFrameworkUtils.getLoginUserId())
                .displayName(reqVO.getDisplayName())
                .signaturePassword(reqVO.getSignaturePassword())
                .build()));
    }

    @PostMapping("/employee-profile/formal/link")
    @Operation(summary = "关联全量系统用户中的正式工")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<Long> linkFormalEmployee(@Valid @RequestBody MesTeamFormalEmployeeLinkReqVO reqVO) {
        return success(runtimeConfigService.linkFormalEmployee(MesTeamFormalEmployeeLinkReqBO.builder()
                .leaderUserId(SecurityFrameworkUtils.getLoginUserId())
                .systemUserId(reqVO.getSystemUserId())
                .displayName(reqVO.getDisplayName())
                .build()));
    }

    @PutMapping("/employee-profile/display-name/update")
    @Operation(summary = "修改当前生产组长关联员工显示名")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<Boolean> updateEmployeeDisplayName(
            @Valid @RequestBody MesTeamEmployeeDisplayNameUpdateReqVO reqVO) {
        runtimeConfigService.renameEmployee(MesTeamEmployeeDisplayNameUpdateReqBO.builder()
                .leaderUserId(SecurityFrameworkUtils.getLoginUserId())
                .employeeProfileId(reqVO.getEmployeeProfileId())
                .displayName(reqVO.getDisplayName())
                .build());
        return success(Boolean.TRUE);
    }

    @PutMapping("/employee-profile/status/update")
    @Operation(summary = "启用或禁用当前生产组长关联员工")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<Boolean> updateEmployeeStatus(@Valid @RequestBody MesTeamEmployeeStatusUpdateReqVO reqVO) {
        runtimeConfigService.updateEmployeeEnabled(MesTeamEmployeeStatusUpdateReqBO.builder()
                .leaderUserId(SecurityFrameworkUtils.getLoginUserId())
                .employeeProfileId(reqVO.getEmployeeProfileId())
                .enabled(reqVO.getEnabled())
                .build());
        return success(Boolean.TRUE);
    }

    @DeleteMapping("/employee-profile/delete")
    @Operation(summary = "删除当前生产组长关联员工并解除责任关联")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<Boolean> deleteEmployee(@RequestParam("employeeProfileId") Long employeeProfileId) {
        runtimeConfigService.deleteEmployee(SecurityFrameworkUtils.getLoginUserId(), employeeProfileId);
        return success(Boolean.TRUE);
    }

    @PutMapping("/employee-profile/temp-signature-pin/reset")
    @Operation(summary = "重置当前生产组长临时工电子签名 PIN 码")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<Boolean> resetTemporarySignaturePin(
            @Valid @RequestBody MesTeamTemporarySignaturePinResetReqVO reqVO) {
        runtimeConfigService.resetTemporaryEmployeeSignaturePin(SecurityFrameworkUtils.getLoginUserId(),
                reqVO.getEmployeeProfileId(), reqVO.getSignaturePin());
        return success(Boolean.TRUE);
    }

    @PutMapping("/employee-profile/temp-signature-password/reset")
    @Operation(summary = "重置当前生产组长临时工电子签名密码")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<Boolean> resetTemporarySignaturePassword(
            @Valid @RequestBody MesTeamTemporarySignaturePasswordResetReqVO reqVO) {
        runtimeConfigService.resetTemporaryEmployeeSignaturePassword(MesTeamTempSignaturePasswordResetReqBO.builder()
                .leaderUserId(SecurityFrameworkUtils.getLoginUserId())
                .employeeProfileId(reqVO.getEmployeeProfileId())
                .signaturePassword(reqVO.getSignaturePassword())
                .build());
        return success(Boolean.TRUE);
    }


    @GetMapping("/employee-profile/audit/list")
    @Operation(summary = "查询当前生产组长生产人员档案操作追溯")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:query')")
    public CommonResult<List<MesTeamMaintenanceAuditRespVO>> getEmployeeAuditList(
            @RequestParam(value = "employeeProfileId", required = false) Long employeeProfileId) {
        return success(runtimeConfigService.listEmployeeAuditRecords(SecurityFrameworkUtils.getLoginUserId(),
                        employeeProfileId)
                .stream()
                .map(MesProcessPoolTeamLeaderController::toMaintenanceAuditRespVO)
                .toList());
    }

    @PostMapping("/team-device/create")
    @Operation(summary = "新增班组设备")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<Long> createTeamDevice(@Valid @RequestBody MesTeamDeviceSaveReqVO reqVO) {
        return success(runtimeConfigService.createDevice(
                cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamDeviceSaveReqBO.builder()
                        .leaderUserId(SecurityFrameworkUtils.getLoginUserId())
                        .deviceCode(reqVO.getDeviceCode())
                        .deviceName(reqVO.getDeviceName())
                        .deviceStatus(reqVO.getDeviceStatus())
                        .build()));
    }

    @GetMapping("/team-device/list")
    @Operation(summary = "查询当前生产组长班组设备")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:query')")
    public CommonResult<List<MesTeamDeviceRespVO>> getTeamDeviceList(
            @RequestParam(value = "enabled", required = false) Boolean enabled) {
        return success(runtimeConfigService.listDevices(SecurityFrameworkUtils.getLoginUserId(), enabled).stream()
                .map(device -> new MesTeamDeviceRespVO()
                        .setDeviceId(device.getId())
                        .setDeviceCode(device.getDeviceCode())
                        .setDeviceName(device.getDeviceName())
                        .setDeviceStatus(device.getDeviceStatus())
                        .setEnabled(device.getEnabled()))
                .toList());
    }

    @PutMapping("/team-device/status/update")
    @Operation(summary = "更新班组设备状态")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<Boolean> updateTeamDeviceStatus(@Valid @RequestBody MesTeamDeviceStatusUpdateReqVO reqVO) {
        runtimeConfigService.updateDeviceStatus(
                cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamDeviceStatusUpdateReqBO.builder()
                        .leaderUserId(SecurityFrameworkUtils.getLoginUserId())
                        .deviceId(reqVO.getDeviceId())
                        .deviceStatus(reqVO.getDeviceStatus())
                        .build());
        return success(Boolean.TRUE);
    }

    @PostMapping("/process-defect-reason/save")
    @Operation(summary = "保存班组工序异常原因")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
    public CommonResult<Long> saveProcessDefectReason(@Valid @RequestBody MesTeamProcessDefectReasonSaveReqVO reqVO) {
        return success(runtimeConfigService.saveProcessDefectReason(
                cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamProcessDefectReasonSaveReqBO.builder()
                        .leaderUserId(SecurityFrameworkUtils.getLoginUserId())
                        .routeProcessId(reqVO.getRouteProcessId())
                        .processId(reqVO.getProcessId())
                        .reasonType(reqVO.getReasonType())
                        .reasonCode(reqVO.getReasonCode())
                        .reasonName(reqVO.getReasonName())
                        .build()));
    }

    @GetMapping("/submission/allocation/trace")
    @Operation(summary = "P6 只读核验报工分配记录")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:query')")
    public CommonResult<MesTeamLeaderAllocationTraceRespVO> getReportAllocationTrace(
            @RequestParam("eventId") Long eventId,
            @RequestParam("workOrderId") Long workOrderId,
            @RequestParam("routeProcessId") Long routeProcessId,
            @RequestParam("processId") Long processId) {
        return success(traceService.getAllocationTrace(eventId, workOrderId, routeProcessId, processId));
    }

    @GetMapping("/order-process/trace")
    @Operation(summary = "P6 只读核验订单工序完成状态")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:query')")
    public CommonResult<MesTeamLeaderOrderProcessTraceRespVO> getOrderProcessTrace(
            @RequestParam("workOrderId") Long workOrderId,
            @RequestParam("routeProcessId") Long routeProcessId,
            @RequestParam("processId") Long processId) {
        return success(traceService.getOrderProcessTrace(workOrderId, routeProcessId, processId));
    }

    @GetMapping("/batch-record/trace")
    @Operation(summary = "P6 只读核验正式批记录回填证据")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:query')")
    public CommonResult<MesTeamLeaderBatchRecordTraceRespVO> getBatchRecordTrace(
            @RequestParam("workOrderId") Long workOrderId,
            @RequestParam("routeProcessId") Long routeProcessId,
            @RequestParam("processId") Long processId) {
        return success(traceService.getBatchRecordTrace(workOrderId, routeProcessId, processId));
    }

    @GetMapping("/production-execution/trace")
    @Operation(summary = "P0 生产执行主闭环追溯")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:query')")
    public CommonResult<MesProductionExecutionTraceRespVO> getProductionExecutionTrace(
            @RequestParam("processPoolEventId") Long processPoolEventId) {
        return success(traceService.getProductionExecutionTrace(processPoolEventId));
    }

    private static MesTeamProductionEmployeeRespVO toProductionEmployeeRespVO(
            MesProcessPoolTeamEmployeeProfileDO profile) {
        return new MesTeamProductionEmployeeRespVO()
                .setId(profile.getId())
                .setSystemUserId(profile.getSystemUserId())
                .setEmployeeCode(profile.getEmployeeCode())
                .setEmployeeName(profile.getEmployeeName())
                .setDisplayName(profile.getDisplayName())
                .setEmployeeType(profile.getEmployeeType())
                .setEnabled(profile.getEnabled())
                .setDisabledAt(profile.getDisabledAt())
                .setSignaturePasswordManagedBy(profile.getSystemUserId() == null
                        ? "TEMPORARY_PROFILE" : "SYSTEM_USER");
    }

    private static MesPqcLeaderPersonnelRespVO toPqcPersonnelRespVO(MesPqcLeaderPersonnelBO personnel) {
        return new MesPqcLeaderPersonnelRespVO()
                .setScopeId(personnel.getScopeId())
                .setSystemUserId(personnel.getSystemUserId())
                .setDisplayName(personnel.getDisplayName())
                .setUsername(personnel.getUsername())
                .setEnabled(personnel.getEnabled());
    }

    private static MesTeamFormalUserCandidateRespVO toFormalUserCandidateRespVO(MesTeamFormalUserCandidateBO candidate) {
        return new MesTeamFormalUserCandidateRespVO()
                .setSystemUserId(candidate.getSystemUserId())
                .setDisplayName(candidate.getDisplayName())
                .setDisabled(candidate.getDisabled())
                .setDisabledReason(candidate.getDisabledReason())
                .setOccupiedByOtherPqcLeader(candidate.getOccupiedByOtherPqcLeader())
                .setOccupiedLeaderUserId(candidate.getOccupiedLeaderUserId());
    }

    private static MesTeamMaintenanceAuditRespVO toMaintenanceAuditRespVO(
            MesProcessPoolTeamMaintenanceAuditDO audit) {
        return new MesTeamMaintenanceAuditRespVO()
                .setId(audit.getId())
                .setOperatorUserId(audit.getOperatorUserId())
                .setActionType(audit.getActionType())
                .setTargetType(audit.getTargetType())
                .setTargetId(audit.getTargetId())
                .setResultStatus(audit.getResultStatus())
                .setChangeSummary(audit.getChangeSummary())
                .setAuditTime(audit.getAuditTime());
    }

    private static MesTeamLeaderActiveOrderRespVO toActiveOrderRespVO(MesTeamLeaderActiveOrderRow activeOrder) {
        return new MesTeamLeaderActiveOrderRespVO()
                .setLeaderUserId(activeOrder.getLeaderUserId())
                .setId(activeOrder.getId())
                .setWorkOrderId(activeOrder.getWorkOrderId())
                .setWorkOrderCode(activeOrder.getWorkOrderCode())
                .setTemporaryFrozen(activeOrder.getTemporaryFrozen())
                .setBatchCode(activeOrder.getBatchCode())
                .setProductName(activeOrder.getProductName())
                .setProductCode(activeOrder.getProductCode())
                .setQuantity(activeOrder.getQuantity())
                .setRouteId(activeOrder.getRouteId())
                .setRouteName(activeOrder.getRouteName())
                .setRouteVersionId(activeOrder.getRouteVersionId())
                .setRouteVersionNo(activeOrder.getRouteVersionNo())
                .setErpFixedQuantitySnapshot(activeOrder.getErpFixedQuantitySnapshot())
                .setProcessRemainingQuantities(toActiveOrderProcessRemainingQuantityRespVOs(
                        activeOrder.getProcessRemainingQuantities()))
                .setReportedProductionProgressPercent(activeOrder.getReportedProductionProgressPercent())
                .setProductionProgressPercent(activeOrder.getProductionProgressPercent())
                .setInspectionProgressPercent(activeOrder.getInspectionProgressPercent())
                .setFormalProductionReviewComplete(activeOrder.getFormalProductionReviewComplete())
                .setReleaseApplyBlockReason(activeOrder.getReleaseApplyBlockReason())
                .setActiveStatus(activeOrder.getActiveStatus())
                .setBusinessStatus(activeOrder.getBusinessStatus())
                .setPendingNonconformanceReviews(activeOrder.getPendingNonconformanceReviews())
                .setJoinedAt(activeOrder.getJoinedAt())
                .setRemovedAt(activeOrder.getRemovedAt())
                .setVersion(activeOrder.getVersion())
                .setReadBlocked(activeOrder.getReadBlocked())
                .setReadBlockReason(activeOrder.getReadBlockReason())
                .setAbnormal(activeOrder.getAbnormal())
                .setAbnormalReason(activeOrder.getAbnormalReason())
                .setAbnormalReportedAt(activeOrder.getAbnormalReportedAt())
                .setReleaseApplicationId(activeOrder.getReleaseApplicationId())
                .setPqcReleaseWorkTaskId(activeOrder.getPqcReleaseWorkTaskId())
                .setReleaseApplicationStatus(activeOrder.getReleaseApplicationStatus())
                .setCompletionWithdrawable(activeOrder.getCompletionWithdrawable())
                .setReleaseCorrectionReceivable(activeOrder.getReleaseCorrectionReceivable())
                .setReleaseSourceSnapshotHash(activeOrder.getReleaseSourceSnapshotHash())
                .setReleaseApplicationVersion(activeOrder.getReleaseApplicationVersion())
                .setQuantityConflict(activeOrder.getQuantityConflict())
                .setHasQuantityConflict(activeOrder.getHasQuantityConflict())
                .setHasParameterAbnormal(activeOrder.getHasParameterAbnormal())
                .setQuantityConflictProcessCount(activeOrder.getQuantityConflictProcessCount())
                .setOverageQuantity(activeOrder.getOverageQuantity())
                .setSimulated(activeOrder.getSimulated())
                .setSimulationStage(activeOrder.getSimulationStage())
                .setSimulationRunId(activeOrder.getSimulationRunId())
                .setStage1GeneratedActiveOrderId(activeOrder.getStage1GeneratedActiveOrderId())
                .setStage1GeneratedWorkOrderCode(activeOrder.getStage1GeneratedWorkOrderCode());
    }

    private static List<MesTeamLeaderActiveOrderRespVO.ProcessRemainingQuantity>
    toActiveOrderProcessRemainingQuantityRespVOs(
            List<MesTeamLeaderActiveOrderRow.ProcessRemainingQuantity> processRemainingQuantities) {
        return processRemainingQuantities.stream()
                .map(item -> new MesTeamLeaderActiveOrderRespVO.ProcessRemainingQuantity()
                        .setRouteProcessId(item.getRouteProcessId())
                        .setProcessId(item.getProcessId())
                        .setPlannedQuantity(item.getPlannedQuantity())
                        .setUpperQuantity(item.getUpperQuantity())
                        .setAllocatedQuantity(item.getAllocatedQuantity())
                        .setRemainingQuantity(item.getRemainingQuantity())
                        .setQuantityConflict(item.getQuantityConflict())
                        .setOverageQuantity(item.getOverageQuantity()))
                .toList();
    }

    public static MesTeamLeaderActiveOrderDetailRespVO toActiveOrderDetailRespVO(
            MesTeamLeaderActiveOrderDetail detail) {
        return new MesTeamLeaderActiveOrderDetailRespVO()
                .setActiveOrderId(detail.getActiveOrderId())
                .setVersion(detail.getVersion())
                .setWorkOrderId(detail.getWorkOrderId())
                .setWorkOrderCode(detail.getWorkOrderCode())
                .setBatchCode(detail.getBatchCode())
                .setWorkOrderQuantity(detail.getWorkOrderQuantity())
                .setDemandBillNo(detail.getDemandBillNo())
                .setDrawingNumber(detail.getDrawingNumber())
                .setProductCode(detail.getProductCode())
                .setProductName(detail.getProductName())
                .setProductSpecification(detail.getProductSpecification())
                .setErpCreateTime(detail.getErpCreateTime())
                .setRouteName(detail.getRouteName())
                .setCompletionPickSnapshotPresent(detail.isCompletionPickSnapshotPresent())
                .setInputMaterialUsages(detail.getInputMaterialUsages().stream()
                        .map(MesProcessPoolTeamLeaderController::toActiveOrderInputMaterialDetailRespVO)
                        .toList())
                .setProcesses(detail.getProcesses().stream()
                        .map(MesProcessPoolTeamLeaderController::toActiveOrderProcessDetailRespVO)
                        .toList())
                .setPqcSubmissions(detail.getPqcSubmissions().stream()
                        .map(MesProcessPoolTeamLeaderController::toActiveOrderPqcSubmissionDetailRespVO).toList())
                .setFormalLossSummary(detail.getFormalLossSummary())
                .setMaterialLossUnitSource(detail.getMaterialLossUnitSource())
                .setActiveOrderStatus(toActiveOrderStatusSummaryRespVO(detail.getActiveOrderStatus()))
                .setPqcProductionRelease(toActiveOrderPqcProductionReleaseSummaryRespVO(
                        detail.getPqcProductionRelease()))
                .setReworkSource(toActiveOrderReworkSourceRespVO(detail.getReworkSource()))
                .setPreviousLossCycles(detail.getPreviousLossCycles().stream()
                        .map(cycle -> new MesTeamLeaderActiveOrderDetailRespVO.PreviousLossCycle(cycle.activeOrderId(),
                                cycle.processes().stream().map(MesProcessPoolTeamLeaderController::toActiveOrderProcessDetailRespVO)
                                        .map(p -> p.setPqcSubmissions(List.of())).toList(), cycle.formalLossSummary())).toList())
                .setOperationFacts(detail.getOperationFacts().stream()
                        .map(MesProcessPoolTeamLeaderController::toActiveOrderOperationFactRespVO)
                        .toList());
    }


    private static MesTeamLeaderActiveOrderDetailRespVO.ReworkSourceDetail toActiveOrderReworkSourceRespVO(
            MesTeamLeaderActiveOrderDetail.ReworkSourceDetail source) {
        if (source == null) {
            return null;
        }
        return new MesTeamLeaderActiveOrderDetailRespVO.ReworkSourceDetail()
                .setCurrentActiveOrderId(source.getCurrentActiveOrderId())
                .setSourceActiveOrderId(source.getSourceActiveOrderId())
                .setSourceBusinessStatus(source.getSourceBusinessStatus())
                .setReviewId(source.getReviewId()).setReviewCode(source.getReviewCode())
                .setNonconformanceReason(source.getNonconformanceReason()).setReviewOpinion(source.getReviewOpinion())
                .setQaUserId(source.getQaUserId()).setDisposedAt(source.getDisposedAt())
                .setQaSignature(toActiveOrderSignatureDetailRespVO(source.getQaSignature()))
                .setQaSignatureEvidence(source.getQaSignatureEvidence())
                .setQaSignatureVerification(source.getQaSignatureVerification());
    }

    private static MesTeamLeaderActiveOrderDetailRespVO.ProcessDetail toActiveOrderProcessDetailRespVO(
            MesTeamLeaderActiveOrderDetail.ProcessDetail process) {
        return new MesTeamLeaderActiveOrderDetailRespVO.ProcessDetail()
                .setRouteProcessId(process.getRouteProcessId())
                .setProcessId(process.getProcessId())
                .setProcessCode(process.getProcessCode())
                .setProcessName(process.getProcessName())
                .setKeyFlag(process.getKeyFlag())
                .setRequiredQuantity(process.getRequiredQuantity())
                .setSubmittedQuantity(process.getSubmittedQuantity())
                .setSubmissionCount(process.getSubmissionCount())
                .setQuantityConflict(process.getQuantityConflict())
                .setOverageQuantity(process.getOverageQuantity())
                .setInputMaterials(process.getInputMaterials().stream()
                        .map(MesProcessPoolTeamLeaderController::toActiveOrderInputMaterialDetailRespVO)
                        .toList())
                .setSupplementMaterials(process.getSupplementMaterials().stream()
                        .map(MesProcessPoolTeamLeaderController::toActiveOrderSupplementMaterialDetailRespVO)
                        .toList())
                .setInternalSubmissions(process.getInternalSubmissions())
                .setSubmissions(process.getSubmissions().stream()
                        .map(MesProcessPoolTeamLeaderController::toActiveOrderSubmissionDetailRespVO)
                        .toList())
                .setPqcSubmissions(process.getPqcSubmissions().stream()
                        .map(MesProcessPoolTeamLeaderController::toActiveOrderPqcSubmissionDetailRespVO)
                        .toList());
    }

    private static MesTeamLeaderActiveOrderDetailRespVO.InputMaterialDetail toActiveOrderInputMaterialDetailRespVO(
            MesTeamLeaderActiveOrderDetail.InputMaterialDetail material) {
        return new MesTeamLeaderActiveOrderDetailRespVO.InputMaterialDetail()
                .setBalanceClass(material.getBalanceClass())
                .setBalanceUnit(material.getBalanceUnit())
                .setBomQuantity(material.getBomQuantity())
                .setUnitName(material.getUnitName())
                .setUnitConflict(material.getUnitConflict())
                .setSourceMatchWarning(material.getSourceMatchWarning())
                .setReplacements(material.getReplacements())
                .setRegistrationRequirements(material.getRegistrationRequirements())
                .setMappedSupplements(material.getMappedSupplements())
                .setRouteOutputProcessNames(material.getRouteOutputProcessNames())
                .setMaterialId(material.getMaterialId())
                .setMaterialCode(material.getMaterialCode())
                .setMaterialName(material.getMaterialName())
                .setMaterialSpecification(material.getMaterialSpecification())
                .setBatchCodes(material.getBatchCodes())
                .setRequestedQuantity(material.getRequestedQuantity())
                .setActualQuantity(material.getActualQuantity())
                .setBaseActualQuantity(material.getBaseActualQuantity())
                .setSourcePickListIds(material.getSourcePickListIds())
                .setSourcePickListNos(material.getSourcePickListNos())
                .setSourcePickListItemIds(material.getSourcePickListItemIds())
                .setSourcePickListDocuments(material.getSourcePickListDocuments().stream()
                        .map(document -> new MesTeamLeaderActiveOrderDetailRespVO.SourcePickListDocument()
                                .setId(document.getId())
                                .setBillNo(document.getBillNo())
                                .setDocumentStatus(document.getDocumentStatus())
                                .setBillDate(document.getBillDate())
                                .setSourcePickListItemIds(document.getSourcePickListItemIds())
                                .setBatchCodes(document.getBatchCodes())
                                .setActualQuantity(document.getActualQuantity())
                                .setProductionOrderNos(document.getProductionOrderNos()))
                        .toList())
                .setSourceSnapshotHash(material.getSourceSnapshotHash());
    }

    private static MesTeamLeaderActiveOrderDetailRespVO.SupplementMaterialDetail
    toActiveOrderSupplementMaterialDetailRespVO(
            MesTeamLeaderActiveOrderDetail.SupplementMaterialDetail material) {
        return new MesTeamLeaderActiveOrderDetailRespVO.SupplementMaterialDetail()
                .setDocumentStatus(material.getDocumentStatus())
                .setMaterialId(material.getMaterialId())
                .setMaterialCode(material.getMaterialCode())
                .setMaterialName(material.getMaterialName())
                .setMaterialSpecification(material.getMaterialSpecification())
                .setBatchCodes(material.getBatchCodes())
                .setRequestedQuantity(material.getRequestedQuantity())
                .setActualQuantity(material.getActualQuantity())
                .setBaseActualQuantity(material.getBaseActualQuantity())
                .setSourceReplenishmentListIds(material.getSourceReplenishmentListIds())
                .setSourceReplenishmentListNos(material.getSourceReplenishmentListNos())
                .setSourceReplenishmentListItemIds(material.getSourceReplenishmentListItemIds());
    }

    private static MesTeamLeaderActiveOrderDetailRespVO.SubmissionDetail toActiveOrderSubmissionDetailRespVO(
            MesTeamLeaderActiveOrderDetail.SubmissionDetail submission) {
        return new MesTeamLeaderActiveOrderDetailRespVO.SubmissionDetail()
                .setEventId(submission.getEventId())
                .setOriginalBusinessIdentityJson(submission.getOriginalBusinessIdentityJson())
                .setSubmittedQuantity(submission.getSubmittedQuantity())
                .setReviewStatus(submission.getReviewStatus())
                .setOriginalOutputQuantity(submission.getOriginalOutputQuantity())
                .setInputLosses(submission.getInputLosses())
                .setInputLossReasons(submission.getInputLossReasons())
                .setOriginalLossQuantity(submission.getOriginalLossQuantity())
                .setProductLossQuantityUnit(submission.getProductLossQuantityUnit())
                .setSubmitterName(submission.getSubmitterName())
                .setReviewerName(submission.getReviewerName())
                .setSubmittedAt(submission.getSubmittedAt())
                .setSubmitterSignature(toActiveOrderSignatureDetailRespVO(submission.getSubmitterSignature()))
                .setReviewerSignature(toActiveOrderSignatureDetailRespVO(submission.getReviewerSignature()))
                .setQuantityConflict(submission.getQuantityConflict())
                .setDevices(submission.getDevices().stream()
                        .map(MesProcessPoolTeamLeaderController::toActiveOrderSubmissionDeviceDetailRespVO)
                        .toList())
                .setDeviceParameters(submission.getDeviceParameters().stream()
                        .map(MesProcessPoolTeamLeaderController::toActiveOrderSubmissionDeviceParameterDetailRespVO)
                        .toList())
                .setClearanceConfirmations(submission.getClearanceConfirmations().stream()
                        .map(MesProcessPoolTeamLeaderController::toActiveOrderClearanceConfirmationDetailRespVO)
                        .toList())
                .setMaterials(toSubmissionMaterialDetailRespVOs(submission.getMaterials()))
                .setLossDetails(submission.getLossDetails().stream()
                        .map(reason -> new MesTeamLeaderActiveOrderDetailRespVO.LossDetail()
                                .setReasonId(reason.getReasonId())
                                .setReasonCode(reason.getReasonCode())
                                .setReasonName(reason.getReasonName())
                                .setQuantity(reason.getQuantity()))
                        .toList());
    }

    private static List<MesTeamLeaderActiveOrderDetailRespVO.SubmissionMaterialDetail>
    toSubmissionMaterialDetailRespVOs(List<MesTeamLeaderActiveOrderDetail.SubmissionMaterialDetail> materials) {
        return materials.stream()
                .map(material -> new MesTeamLeaderActiveOrderDetailRespVO.SubmissionMaterialDetail()
                        .setMaterialId(material.getMaterialId())
                        .setMaterialCode(material.getMaterialCode())
                        .setMaterialName(material.getMaterialName())
                        .setMaterialSpecification(material.getMaterialSpecification())
                        .setOutputQuantity(material.getOutputQuantity())
                        .setLossQuantity(material.getLossQuantity())
                        .setLossDetails(material.getLossDetails().stream()
                                .map(reason -> new MesTeamLeaderActiveOrderDetailRespVO.LossDetail()
                                        .setReasonId(reason.getReasonId())
                                        .setReasonCode(reason.getReasonCode())
                                        .setReasonName(reason.getReasonName())
                                        .setQuantity(reason.getQuantity()))
                                .toList())
                        .setDevices(material.getDevices().stream()
                                .map(MesProcessPoolTeamLeaderController::toActiveOrderSubmissionDeviceDetailRespVO)
                                .toList())
                        .setDeviceParameters(material.getDeviceParameters().stream()
                                .map(MesProcessPoolTeamLeaderController::toActiveOrderSubmissionDeviceParameterDetailRespVO)
                                .toList()))
                .toList();
    }

    private static MesTeamLeaderActiveOrderDetailRespVO.SubmissionDeviceParameterDetail
    toActiveOrderSubmissionDeviceParameterDetailRespVO(
            MesTeamLeaderActiveOrderDetail.SubmissionDeviceParameterDetail parameter) {
        return new MesTeamLeaderActiveOrderDetailRespVO.SubmissionDeviceParameterDetail()
                .setDeviceId(parameter.getDeviceId())
                .setDeviceCode(parameter.getDeviceCode())
                .setDeviceName(parameter.getDeviceName())
                .setParameterCode(parameter.getParameterCode())
                .setParameterName(parameter.getParameterName())
                .setUnit(parameter.getUnit())
                .setValue(parameter.getValue())
                .setTextValue(parameter.getTextValue())
                .setValidationMode(parameter.getValidationMode())
                .setRanges(parameter.getRanges())
                .setLowerLimit(parameter.getLowerLimit())
                .setUpperLimit(parameter.getUpperLimit())
                .setParameterStatus(parameter.getParameterStatus());
    }

    private static MesTeamLeaderActiveOrderDetailRespVO.ClearanceConfirmationDetail
    toActiveOrderClearanceConfirmationDetailRespVO(
            MesTeamLeaderActiveOrderDetail.ClearanceConfirmationDetail confirmation) {
        return new MesTeamLeaderActiveOrderDetailRespVO.ClearanceConfirmationDetail()
                .setKey(confirmation.getKey())
                .setLabel(confirmation.getLabel())
                .setConfirmed(confirmation.getConfirmed())
                .setDescription(confirmation.getDescription());
    }

    private static MesTeamLeaderActiveOrderDetailRespVO.SubmissionDeviceDetail toActiveOrderSubmissionDeviceDetailRespVO(
            MesTeamLeaderActiveOrderDetail.SubmissionDeviceDetail device) {
        return new MesTeamLeaderActiveOrderDetailRespVO.SubmissionDeviceDetail()
                .setDeviceId(device.getDeviceId())
                .setDeviceCode(device.getDeviceCode())
                .setDeviceName(device.getDeviceName())
                .setInMeteringValidityPeriod(device.getInMeteringValidityPeriod());
    }

    private static MesTeamLeaderActiveOrderDetailRespVO.PqcSubmissionDetail toActiveOrderPqcSubmissionDetailRespVO(
            MesTeamLeaderActiveOrderDetail.PqcSubmissionDetail submission) {
        return new MesTeamLeaderActiveOrderDetailRespVO.PqcSubmissionDetail()
                .setPqcTaskId(submission.getPqcTaskId())
                .setPqcTaskIds(submission.getPqcTaskIds())
                .setSubmittedEventId(submission.getSubmittedEventId())
                .setSubmittedEventIds(submission.getSubmittedEventIds())
                .setOriginalBusinessIdentities(submission.getOriginalBusinessIdentities())
                .setProductionEventId(submission.getProductionEventId())
                .setProductionEventIds(submission.getProductionEventIds())
                .setProductionSubmitterSignatures(submission.getProductionSubmitterSignatures().stream()
                        .map(MesProcessPoolTeamLeaderController::toActiveOrderSignatureDetailRespVO)
                        .toList())
                .setQaProcessId(submission.getQaProcessId())
                .setQaProcessCode(submission.getQaProcessCode())
                .setQaProcessName(submission.getQaProcessName())
                .setQaProcessSort(submission.getQaProcessSort())
                .setQaItemCode(submission.getQaItemCode())
                .setInspectionRuleKey(submission.getInspectionRuleKey())
                .setInspectionType(submission.getInspectionType())
                .setBusinessDate(submission.getBusinessDate())
                .setInspectionDate(submission.getInspectionDate())
                .setShiftCode(submission.getShiftCode())
                .setRoundNo(submission.getRoundNo())
                .setInspectionGroupNo(submission.getInspectionGroupNo())
                .setReviewStatuses(submission.getReviewStatuses())
                .setQaConcessionClosed(submission.getQaConcessionClosed())
                .setQaClosedDisposition(submission.getQaClosedDisposition())
                .setActualInspectionQuantity(submission.getActualInspectionQuantity())
                .setScrapQuantity(submission.getScrapQuantity())
                .setSubmittedInspectionQuantity(submission.getSubmittedInspectionQuantity())
                .setSubmittedScrapQuantity(submission.getSubmittedScrapQuantity())
                .setTaskStatus(submission.getTaskStatus())
                .setSubmitterName(submission.getSubmitterName())
                .setReviewerName(submission.getReviewerName())
                .setSubmitterSignatures(submission.getSubmitterSignatures().stream()
                        .map(MesProcessPoolTeamLeaderController::toActiveOrderSignatureDetailRespVO)
                        .toList())
                .setReviewerSignatures(submission.getReviewerSignatures().stream()
                        .map(MesProcessPoolTeamLeaderController::toActiveOrderSignatureDetailRespVO)
                        .toList())
                .setSubmittedItems(submission.getSubmittedItems().stream()
                        .map(MesProcessPoolTeamLeaderController::toActiveOrderPqcSubmissionItemDetailRespVO)
                        .toList())
                .setProcessInspectionItems(submission.getProcessInspectionItems().stream()
                        .map(MesProcessPoolTeamLeaderController::toActiveOrderPqcSubmissionItemDetailRespVO)
                        .toList());
    }

    private static MesTeamLeaderActiveOrderDetailRespVO.SignatureDetail toActiveOrderSignatureDetailRespVO(
            MesTeamLeaderActiveOrderDetail.SignatureDetail signature) {
        if (signature == null) {
            return null;
        }
        return new MesTeamLeaderActiveOrderDetailRespVO.SignatureDetail()
                .setSignatureId(signature.getSignatureId())
                .setSignerName(signature.getSignerName())
                .setSignedAt(signature.getSignedAt())
                .setCompletedAt(SignatureBusinessTime.completedAt(signature.getBusinessOccurredAt(), signature.getSignedAt()))
                .setRole(signature.getRole())
                .setSignerNameStatus(signature.getSignerNameStatus())
                .setVerification(signature.getVerification());
    }

    private static MesTeamLeaderActiveOrderDetailRespVO.PqcProductionReleaseSummary
            toActiveOrderPqcProductionReleaseSummaryRespVO(
            MesTeamLeaderActiveOrderDetail.PqcProductionReleaseSummary summary) {
        if (summary == null) {
            return null;
        }
        return new MesTeamLeaderActiveOrderDetailRespVO.PqcProductionReleaseSummary()
                .setStatus(summary.getStatus())
                .setStatusLabel(summary.getStatusLabel())
                .setSignature(toActiveOrderSignatureDetailRespVO(summary.getSignature()));
    }

    private static MesTeamLeaderActiveOrderDetailRespVO.ActiveOrderStatusSummary
            toActiveOrderStatusSummaryRespVO(
            MesTeamLeaderActiveOrderDetail.ActiveOrderStatusSummary summary) {
        if (summary == null) {
            return null;
        }
        return new MesTeamLeaderActiveOrderDetailRespVO.ActiveOrderStatusSummary()
                .setStatus(summary.getStatus())
                .setStatusLabel(summary.getStatusLabel());
    }

    private static MesTeamLeaderActiveOrderDetailRespVO.OperationFact toActiveOrderOperationFactRespVO(
            MesTeamLeaderActiveOrderDetail.OperationFact fact) {
        return new MesTeamLeaderActiveOrderDetailRespVO.OperationFact()
                .setId(fact.getId())
                .setOperationType(fact.getOperationType())
                .setOperationName(fact.getOperationName())
                .setHandoverFromName(fact.getHandoverFromName()).setHandoverToName(fact.getHandoverToName()).setHandoverReason(fact.getHandoverReason())
                .setSourceType(fact.getSourceType())
                .setSourceId(fact.getSourceId())
                .setActorUserId(fact.getActorUserId())
                .setActorName(fact.getActorName())
                .setSignatureId(fact.getSignatureId())
                .setSignedAt(fact.getSignedAt())
                .setCompletedAt(SignatureBusinessTime.completedAt(fact.getBusinessOccurredAt(), fact.getSignedAt()))
                .setNonconformanceReason(fact.getNonconformanceReason())
                .setReviewMaterialUrl(fact.getReviewMaterialUrl())
                .setReviewMaterialFileId(fact.getReviewMaterialFileId())
                .setReviewMaterialsJson(fact.getReviewMaterialsJson())
                .setReviewOpinion(fact.getReviewOpinion())
                .setDisposition(fact.getDisposition())
                .setQaSignature(fact.getQaSignature())
                .setQaUserId(fact.getQaUserId())
                .setResultStatus(fact.getResultStatus())
                .setOccurredAt(fact.getOccurredAt())
                .setSourceSnapshotHash(fact.getSourceSnapshotHash());
    }

    private static MesTeamLeaderActiveOrderDetailRespVO.PqcSubmissionItemDetail toActiveOrderPqcSubmissionItemDetailRespVO(
            MesTeamLeaderActiveOrderDetail.PqcSubmissionItemDetail item) {
        return new MesTeamLeaderActiveOrderDetailRespVO.PqcSubmissionItemDetail()
                .setPqcTaskId(item.getPqcTaskId())
                .setSubmittedEventId(item.getSubmittedEventId())
                .setAggregateDetailId(item.getAggregateDetailId())
                .setSampleNo(item.getSampleNo())
                .setItemCode(item.getItemCode())
                .setItemName(item.getItemName())
                .setInspectionMethod(item.getInspectionMethod())
                .setStandardText(item.getStandardText())
                .setMeasuredValue(item.getMeasuredValue())
                .setItemResult(item.getItemResult())
                .setJudgement(item.getJudgement())
                .setSelectedEquipmentId(item.getSelectedEquipmentId())
                .setSelectedEquipmentCode(item.getSelectedEquipmentCode())
                .setSelectedEquipmentName(item.getSelectedEquipmentName())
                .setSelectedEquipmentNumber(item.getSelectedEquipmentNumber());
    }

    private static MesTeamLeaderActiveOrderReleaseApplyRespVO toActiveOrderReleaseApplyRespVO(
            MesTeamLeaderActiveOrderReleaseApplicationResult result) {
        return new MesTeamLeaderActiveOrderReleaseApplyRespVO()
                .setApplicationId(result.getApplicationId())
                .setRequestIdempotencyKey(result.getRequestIdempotencyKey())
                .setActiveOrderId(result.getActiveOrderId())
                .setWorkOrderId(result.getWorkOrderId())
                .setWorkOrderCode(result.getWorkOrderCode())
                .setBatchCode(result.getBatchCode())
                .setRouteId(result.getRouteId())
                .setRouteVersionId(result.getRouteVersionId())
                .setBatchExecutionId(result.getBatchExecutionId())
                .setPqcReleaseWorkTaskId(result.getPqcReleaseWorkTaskId())
                .setStatus(result.getStatus())
                .setSourceSnapshotHash(result.getSourceSnapshotHash())
                .setVersion(result.getVersion())
                .setAppliedAt(result.getAppliedAt());
    }

    private static MesTeamLeaderActiveOrderRebuildPreviewRespVO toActiveOrderRebuildPreviewRespVO(
            MesTeamLeaderActiveOrderRebuildPreview preview) {
        return new MesTeamLeaderActiveOrderRebuildPreviewRespVO()
                .setActiveOrderId(preview.getActiveOrderId())
                .setHasHistoricalRuntimeData(preview.isHasHistoricalRuntimeData())
                .setProductionReportCount(preview.getProductionReportCount())
                .setProductionProgressCount(preview.getProductionProgressCount())
                .setPqcInspectionResultCount(preview.getPqcInspectionResultCount())
                .setProcessSnapshotCount(preview.getProcessSnapshotCount())
                .setPqcTaskCount(preview.getPqcTaskCount())
                .setReleaseApplicationCount(preview.getReleaseApplicationCount())
                .setEventCount(preview.getEventCount());
    }

    private static MesTeamLeaderActiveOrderRebuildResultRespVO toActiveOrderRebuildResultRespVO(
            MesTeamLeaderActiveOrderRebuildResult result) {
        return new MesTeamLeaderActiveOrderRebuildResultRespVO()
                .setActiveOrderId(result.getActiveOrderId())
                .setHistoricalRuntimeDataDeleted(result.isHistoricalRuntimeDataDeleted())
                .setDeletedProductionReportCount(result.getDeletedProductionReportCount())
                .setDeletedProductionProgressCount(result.getDeletedProductionProgressCount())
                .setDeletedPqcInspectionResultCount(result.getDeletedPqcInspectionResultCount())
                .setDeletedProcessSnapshotCount(result.getDeletedProcessSnapshotCount())
                .setDeletedPqcTaskCount(result.getDeletedPqcTaskCount())
                .setRebuiltProcessSnapshotCount(result.getRebuiltProcessSnapshotCount())
                .setRebuiltPqcTaskCount(result.getRebuiltPqcTaskCount());
    }

    private static MesTeamLeaderActiveOrderVersionUpgradePreviewRespVO toActiveOrderVersionUpgradePreviewRespVO(
            MesTeamLeaderActiveOrderVersionUpgradePreview preview) {
        return new MesTeamLeaderActiveOrderVersionUpgradePreviewRespVO()
                .setActiveOrderId(preview.getActiveOrderId())
                .setWorkOrderId(preview.getWorkOrderId())
                .setWorkOrderCode(preview.getWorkOrderCode())
                .setAllLatestFormalVersions(preview.getAllLatestFormalVersions())
                .setPerVersionSelectionAllowed(preview.getPerVersionSelectionAllowed())
                .setSubmittable(preview.getSubmittable())
                .setBlockers(preview.getBlockers())
                .setCurrentVersions(toActiveOrderVersionUpgradeLines(preview.getCurrentVersions()))
                .setTargetVersions(toActiveOrderVersionUpgradeLines(preview.getTargetVersions()));
    }

    private static List<MesTeamLeaderActiveOrderVersionUpgradePreviewRespVO.VersionLine>
    toActiveOrderVersionUpgradeLines(List<MesTeamLeaderActiveOrderVersionUpgradeVersionLine> lines) {
        return lines.stream()
                .map(line -> new MesTeamLeaderActiveOrderVersionUpgradePreviewRespVO.VersionLine()
                        .setObjectType(line.getObjectType())
                        .setObjectName(line.getObjectName())
                        .setObjectId(line.getObjectId())
                        .setCurrentVersionId(line.getCurrentVersionId())
                        .setCurrentVersionNo(line.getCurrentVersionNo())
                        .setTargetVersionId(line.getTargetVersionId())
                        .setTargetVersionNo(line.getTargetVersionNo())
                        .setChanged(line.getChanged()))
                .toList();
    }

    private static MesTeamLeaderActiveOrderVersionUpgradeSubmitRespVO toActiveOrderVersionUpgradeSubmitRespVO(
            MesTeamLeaderActiveOrderVersionUpgradeSubmitResult result) {
        return new MesTeamLeaderActiveOrderVersionUpgradeSubmitRespVO()
                .setActiveOrderId(result.getActiveOrderId())
                .setRequestCode(result.getRequestCode())
                .setApprovalStatus(result.getApprovalStatus())
                .setFreezeStatus(result.getFreezeStatus());
    }

    private static MesTeamLeaderActiveOrderSimulationRespVO toActiveOrderSimulationRespVO(
            MesTeamLeaderActiveOrderSimulationResult result) {
        return new MesTeamLeaderActiveOrderSimulationRespVO()
                .setActiveOrderId(result.getActiveOrderId())
                .setProductionSubmitCount(result.getProductionSubmitCount())
                .setProductionReviewCount(result.getProductionReviewCount())
                .setPqcSubmitCount(result.getPqcSubmitCount())
                .setPqcReviewCount(result.getPqcReviewCount())
                .setProductionProgressPercent(result.getProductionProgressPercent())
                .setInspectionProgressPercent(result.getInspectionProgressPercent());
    }

    private static MesTeamLeaderActiveOrderCandidateRespVO toActiveOrderCandidateRespVO(
            MesTeamLeaderActiveOrderCandidateBO candidate) {
        return new MesTeamLeaderActiveOrderCandidateRespVO()
                .setWorkOrderId(candidate.getWorkOrderId())
                .setWorkOrderCode(candidate.getWorkOrderCode())
                .setProjectCode(candidate.getProjectCode())
                .setProductName(candidate.getProductName())
                .setMaterialChoices(candidate.getMaterialChoices())
                .setCandidateState(candidate.getCandidateState())
                .setEligible(candidate.isEligible())
                .setIneligibleReason(candidate.getIneligibleReason());
    }

    private static MesTeamLeaderActiveOrderTransferTraceRespVO toActiveOrderTransferTraceRespVO(
            MesProcessPoolActiveOrderTransferTraceDO trace) {
        return new MesTeamLeaderActiveOrderTransferTraceRespVO()
                .setId(trace.getId())
                .setActiveOrderId(trace.getActiveOrderId())
                .setWorkOrderId(trace.getWorkOrderId())
                .setRouteId(trace.getRouteId())
                .setRouteVersionId(trace.getRouteVersionId())
                .setSourceType(trace.getSourceType())
                .setDirection(trace.getDirection())
                .setTransferId(trace.getTransferId())
                .setTransferLineId(trace.getTransferLineId())
                .setTransferDetailId(trace.getTransferDetailId())
                .setMaterialStockId(trace.getMaterialStockId())
                .setBatchId(trace.getBatchId())
                .setItemId(trace.getItemId())
                .setQuantity(trace.getQuantity())
                .setSourceObjectType(trace.getSourceObjectType())
                .setSourceObjectId(trace.getSourceObjectId())
                .setSourceObjectCode(trace.getSourceObjectCode())
                .setSourceStatus(trace.getSourceStatus())
                .setSourceOccurredAt(trace.getSourceOccurredAt())
                .setIdempotencyKey(trace.getIdempotencyKey())
                .setSourceSnapshotJson(trace.getSourceSnapshotJson());
    }

    private static MesTeamLeaderReportAllocationSnapshotRespVO toReportAllocationSnapshotRespVO(
            MesReportAllocationSnapshot snapshot) {
        return new MesTeamLeaderReportAllocationSnapshotRespVO().setEventId(snapshot.getEventId())
                .setVersion(snapshot.getVersion()).setPoolQuantity(snapshot.getPoolQuantity())
                .setReleasedAllocatedQuantity(snapshot.getReleasedAllocatedQuantity())
                .setEditableAllocatedQuantity(snapshot.getEditableAllocatedQuantity())
                .setTotalAllocatedQuantity(snapshot.getTotalAllocatedQuantity())
                .setUnallocatedQuantity(snapshot.getUnallocatedQuantity())
                .setLines(snapshot.getLines().stream().map(line ->
                        new MesTeamLeaderReportAllocationSnapshotRespVO.Line()
                                .setAllocationId(line.getAllocationId()).setActiveOrderId(line.getActiveOrderId())
                                .setWorkOrderId(line.getWorkOrderId()).setWorkOrderCode(line.getWorkOrderCode())
                                .setRouteProcessId(line.getRouteProcessId()).setProcessId(line.getProcessId())
                                .setAllocatedQuantity(line.getAllocatedQuantity())
                                .setOverageQuantity(line.getOverageQuantity())
                                .setNeedsAdjustment(line.getNeedsAdjustment())
                                .setAllocationMode(line.getAllocationMode()).setReleased(line.getReleased())
                                .setEditable(line.getEditable())).toList());
    }

    private static MesTeamLeaderReportAllocationAuditRespVO toReportAllocationAuditRespVO(
            MesProcessPoolReportAllocationAdjustmentAuditDO audit) {
        return new MesTeamLeaderReportAllocationAuditRespVO().setId(audit.getId()).setEventId(audit.getEventId())
                .setAllocationVersion(audit.getAllocationVersion())
                .setSourceAllocationId(audit.getSourceAllocationId()).setActiveOrderId(audit.getActiveOrderId())
                .setWorkOrderId(audit.getWorkOrderId()).setRouteProcessId(audit.getRouteProcessId())
                .setProcessId(audit.getProcessId()).setBeforeQuantity(audit.getBeforeQuantity())
                .setAfterQuantity(audit.getAfterQuantity()).setDeltaQuantity(audit.getDeltaQuantity())
                .setActorUserId(audit.getActorUserId()).setAdjustmentReason(audit.getAdjustmentReason())
                .setAllocationMode(audit.getAllocationMode()).setChangeSource(audit.getChangeSource())
                .setOccurredAt(audit.getOccurredAt());
    }
}
