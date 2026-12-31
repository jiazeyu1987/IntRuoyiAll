package cn.iocoder.yudao.module.mes.controller.admin.pro.productionrelease;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.productionrelease.vo.MesPqcProductionReleaseApproveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.productionrelease.vo.MesPqcProductionReleaseDecisionRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.productionrelease.vo.MesPqcProductionReleasePageItemRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.productionrelease.vo.MesPqcProductionReleasePageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.productionrelease.vo.MesPqcProductionReleaseRejectReqVO;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowExceptionAdvice;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowFailureRespVO;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcProductionReleaseApproveCommand;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcProductionReleaseDecisionResult;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcProductionReleasePageItem;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcProductionReleaseRevocationService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcProductionReleasePageQuery;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcProductionReleaseRejectCommand;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcProductionReleaseService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseRehearsalService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionFileService;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - MES 生产放行")
@RestController
@RequestMapping("/mes/pro/production-release")
@Validated
public class MesProductionReleaseController {

    private final MesPqcProductionReleaseService pqcProductionReleaseService;
    @jakarta.annotation.Resource private MesReleaseRehearsalService signatureFlows;
    @jakarta.annotation.Resource private MesPqcInspectionFileService inspectionFiles;
    @jakarta.annotation.Resource private PermissionApi permissions;

    public MesProductionReleaseController(MesPqcProductionReleaseService pqcProductionReleaseService) {
        this.pqcProductionReleaseService = pqcProductionReleaseService;
    }

    @ExceptionHandler(MesReleaseFlowBlockerException.class)
    public CommonResult<MesReleaseFlowFailureRespVO> handleReleaseFlowBlocker(
            MesReleaseFlowBlockerException exception) {
        return MesReleaseFlowExceptionAdvice.toResult(exception);
    }

    @PostMapping("/pqc/approve")
    @Operation(summary = "PQC 批准生产放行申请")
    @PreAuthorize("@ss.hasPermission('mes:pro-production-release:pqc-approve')")
    public CommonResult<MesPqcProductionReleaseDecisionRespVO> approve(
            @Valid @RequestBody MesPqcProductionReleaseApproveReqVO reqVO) {
        return success(toResp(pqcProductionReleaseService.approve(SecurityFrameworkUtils.getLoginUserId(),
                new MesPqcProductionReleaseApproveCommand()
                        .setApplicationId(reqVO.getApplicationId())
                        .setPqcReleaseWorkTaskId(reqVO.getPqcReleaseWorkTaskId())
                        .setExpectedVersion(reqVO.getExpectedVersion())
                        .setIdempotencyKey(reqVO.getIdempotencyKey())
                        .setApprovalOpinion(reqVO.getApprovalOpinion())
                        .setSignaturePassword(reqVO.getSignaturePassword()))));
    }

    @jakarta.annotation.Resource private MesPqcProductionReleaseRevocationService revocations;

    @PostMapping("/pqc/revoke")
    @Operation(summary = "上市放行前撤销当前生产放行")
    @PreAuthorize("@ss.hasPermission('mes:pro-production-release:pqc-approve')")
    public CommonResult<Long> revoke(@Valid @RequestBody MesPqcProductionReleaseRevocationService.Request request) {
        return success(revocations.revoke(SecurityFrameworkUtils.getLoginUserId(), request));
    }

    @PostMapping("/pqc/reject")
    @Operation(summary = "PQC 拒绝生产放行申请")
    @PreAuthorize("@ss.hasPermission('mes:pro-production-release:pqc-approve')")
    public CommonResult<MesPqcProductionReleaseDecisionRespVO> reject(
            @Valid @RequestBody MesPqcProductionReleaseRejectReqVO reqVO) {
        return success(toResp(pqcProductionReleaseService.reject(SecurityFrameworkUtils.getLoginUserId(),
                new MesPqcProductionReleaseRejectCommand()
                        .setApplicationId(reqVO.getApplicationId())
                        .setPqcReleaseWorkTaskId(reqVO.getPqcReleaseWorkTaskId())
                        .setExpectedVersion(reqVO.getExpectedVersion())
                        .setIdempotencyKey(reqVO.getIdempotencyKey())
                        .setRejectReason(reqVO.getRejectReason()))));
    }

    @PostMapping("/pqc/prepare")
    @Operation(summary = "准备当前 PQC 任务的批次追溯并读取放行回执")
    @PreAuthorize("@ss.hasPermission('mes:pro-production-release:query') and @ss.hasPermission('mes:pro-production-release:pqc-approve')")
    public CommonResult<MesPqcProductionReleaseDecisionRespVO> prepare(
            @RequestParam("applicationId") @NotNull Long applicationId,
            @RequestParam("pqcReleaseWorkTaskId") @NotNull Long workTaskId) {
        return success(toResp(pqcProductionReleaseService.prepare(
                SecurityFrameworkUtils.getLoginUserId(), applicationId, workTaskId)));
    }

    @GetMapping("/get")
    @Operation(summary = "取得生产放行申请权威回执")
    @Parameter(name = "applicationId", required = true)
    @PreAuthorize("@ss.hasPermission('mes:pro-production-release:query')")
    public CommonResult<MesPqcProductionReleaseDecisionRespVO> get(
            @RequestParam("applicationId") @NotNull Long applicationId) {
        return success(toResp(pqcProductionReleaseService.get(
                SecurityFrameworkUtils.getLoginUserId(), applicationId)));
    }

    @GetMapping("/pqc/page")
    @Operation(summary = "取得 PQC 生产放行分页")
    @PreAuthorize("@ss.hasPermission('mes:pro-production-release:query')")
    public CommonResult<PageResult<MesPqcProductionReleasePageItemRespVO>> getPqcReleasePage(
            @Valid MesPqcProductionReleasePageReqVO reqVO) {
        Long actor = SecurityFrameworkUtils.getLoginUserId();
        var flows = new java.util.HashMap<Long, MesReleaseRehearsalService.Item>();
        String view = reqVO.getViewStatus();
        var signed = new java.util.HashSet<Long>();
        if ("PENDING".equals(view) || "COMPLETED".equals(view)) {
            signed.addAll(signatureFlows.completedApplicationIds());
        }
        // 旧链接仍须通过原任务、申请和候选人校验，只返回已处理结果，不再进入签署。
        if ("PENDING".equals(view) && signed.contains(reqVO.getApplicationId())) {
            view = "COMPLETED";
        }
        if (Boolean.TRUE.equals(reqVO.getIncludeReleaseRehearsals()) && "PENDING".equals(view)
                && permissions.hasAnyPermissions(actor, "mes:pro-production-release:pqc-approve")) {
            for (var item : signatureFlows.list(actor, MesReleaseRehearsalService.Stage.PQC)) {
                flows.put(item.applicationId(), item);
                if (reqVO.getApplicationId() == null && item.productionSignatureId() != null
                        && item.marketSignatureId() == null) {
                    signed.add(item.applicationId());
                }
            }
        }
        PageResult<MesPqcProductionReleasePageItem> page = pqcProductionReleaseService.getPqcReleasePage(
                actor, new MesPqcProductionReleasePageQuery()
                        .setSignedApplicationIds(java.util.List.copyOf(signed))
                        .setPageNo(reqVO.getPageNo())
                        .setPageSize(reqVO.getPageSize())
                        .setListFilters(reqVO.getListFilters())
                        .setViewStatus(view)
                        .setWorkOrderCode(reqVO.getWorkOrderCode())
                        .setBatchCode(reqVO.getBatchCode())
                        .setApplicationId(reqVO.getApplicationId())
                        .setPqcReleaseWorkTaskId(reqVO.getPqcReleaseWorkTaskId()));
        if (page.getList().isEmpty()) return success(new PageResult<>(page.getTotal()));
        var links = inspectionFiles.releaseLinks(page.getList());
        return success(new PageResult<>(page.getList().stream()
                .map(item -> toPageItemResp(item).setSignatureFlow(flows.get(item.getApplicationId()))
                        .setInspectionFiles(links.getOrDefault(item.getApplicationId(), java.util.List.of())))
                .toList(), page.getTotal()));
    }

    private MesPqcProductionReleasePageItemRespVO toPageItemResp(MesPqcProductionReleasePageItem item) {
        return new MesPqcProductionReleasePageItemRespVO()
                .setApplicationId(item.getApplicationId())
                .setPqcReleaseWorkTaskId(item.getPqcReleaseWorkTaskId())
                .setVersion(item.getVersion())
                .setViewStatus(item.getViewStatus())
                .setApplicationStatus(item.getApplicationStatus())
                .setActiveOrderId(item.getActiveOrderId())
                .setWorkOrderId(item.getWorkOrderId())
                .setWorkOrderCode(item.getWorkOrderCode())
                .setBatchCode(item.getBatchCode())
                .setProjectCode(item.getProjectCode())
                .setRegulationFileName(item.getRegulationFileName())
                .setProductId(item.getProductId())
                .setBatchExecutionId(item.getBatchExecutionId())
                .setAppliedAt(item.getAppliedAt())
                .setAppliedBy(item.getAppliedBy())
                .setDecidedAt(item.getDecidedAt())
                .setDecidedBy(item.getDecidedBy())
                .setUnderReview(item.getUnderReview())
                .setNonconformanceReviewId(item.getNonconformanceReviewId())
                .setNonconformanceDisposition(item.getNonconformanceDisposition())
                .setNonconformanceReason(item.getNonconformanceReason())
                .setNonconformanceClosedAt(item.getNonconformanceClosedAt())
                .setApprovalReady(item.getApprovalReady())
                .setApprovalBlockerReason(item.getApprovalBlockerReason())
                .setApprovalBlockerSuggestion(item.getApprovalBlockerSuggestion());
    }

    private MesPqcProductionReleaseDecisionRespVO toResp(MesPqcProductionReleaseDecisionResult result) {
        return new MesPqcProductionReleaseDecisionRespVO()
                .setApplicationId(result.getApplicationId())
                .setPqcReleaseWorkTaskId(result.getPqcReleaseWorkTaskId())
                .setDecision(result.getDecision())
                .setStatus(result.getStatus())
                .setRejectReason(result.getRejectReason())
                .setOrderExceptions(result.getOrderExceptions())
                .setDecisionIdempotencyKey(result.getDecisionIdempotencyKey())
                .setDecisionPayloadHash(result.getDecisionPayloadHash())
                .setBatchExecutionId(result.getBatchExecutionId())
                .setSignatureId(result.getSignatureId())
                .setBatchRecordEvidenceIds(result.getBatchRecordEvidenceIds())
                .setProcessInspectionEvidenceIds(result.getProcessInspectionEvidenceIds())
                .setProcessInspectionFormCenterInstanceIds(result.getProcessInspectionFormCenterInstanceIds())
                .setLossReportEvidenceIds(result.getLossReportEvidenceIds())
                .setLossReportFormCenterInstanceIds(result.getLossReportFormCenterInstanceIds())
                .setLossReportFieldAuditIds(result.getLossReportFieldAuditIds())
                .setLossReportFieldAuditHeadHashes(result.getLossReportFieldAuditHeadHashes())
                .setSourceSnapshotHash(result.getSourceSnapshotHash())
                .setReportSnapshotHash(result.getReportSnapshotHash())
                .setVersion(result.getVersion())
                .setDecidedBy(result.getDecidedBy())
                .setDecidedAt(result.getDecidedAt());
    }
}
