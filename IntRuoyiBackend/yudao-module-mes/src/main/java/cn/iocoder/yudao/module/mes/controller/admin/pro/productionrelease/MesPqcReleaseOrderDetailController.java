package cn.iocoder.yudao.module.mes.controller.admin.pro.productionrelease;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePreviewMetadataRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.gxpaudit.MesGxpAuditControllerSupport;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.MesProcessPoolTeamLeaderController;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderDetailRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.kingdee.MesKingdeeProductionMaterialListRespVO;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcReleaseOrderDetailService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcReleaseRegulationService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcReleaseSopService;
import cn.iocoder.yudao.module.mes.service.pro.route.MesRouteProcessSopPreviewService;
import cn.iocoder.yudao.module.system.controller.admin.gxpaudit.vo.GxpAuditEventPageReqVO;
import cn.iocoder.yudao.module.system.controller.admin.gxpaudit.vo.GxpAuditEventRespVO;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditQueryService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOrderException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/mes/pro/production-release/pqc")
@RequiredArgsConstructor
public class MesPqcReleaseOrderDetailController {
    private final MesPqcReleaseOrderDetailService service;
    private final GxpAuditQueryService gxpAuditQueryService;
    private final MesPqcReleaseRegulationService regulations;
    private final MesPqcReleaseSopService sops;
    private final MesRouteProcessSopPreviewService preview;

    @GetMapping("/order-detail")
    @PreAuthorize("@ss.hasPermission('mes:pro-production-release:query')")
    public CommonResult<Result> get(@RequestParam("applicationId") Long applicationId) {
        var review = service.getReview(SecurityFrameworkUtils.getLoginUserId(), applicationId);
        var result = review.order();
        return CommonResult.success(new Result(
                MesProcessPoolTeamLeaderController.toActiveOrderDetailRespVO(result.detail()),
                result.productionMaterialLists(), review.orderExceptions(),
                regulations.links(result.detail().getPqcSubmissions()),
                sops.links(SecurityFrameworkUtils.getLoginUserId(), applicationId, result.detail())));
    }

    @GetMapping("/inspection-regulation/metadata")
    @PreAuthorize("@ss.hasPermission('mes:pro-production-release:query')")
    public CommonResult<DccControlledFilePreviewMetadataRespVO> inspectionMetadata(
            @RequestParam("applicationId") Long applicationId, @RequestParam("taskId") Long taskId,
            HttpServletRequest request) {
        var file = regulations.preview(SecurityFrameworkUtils.getLoginUserId(), applicationId, taskId);
        return CommonResult.success(preview.metadata(file, request));
    }

    @GetMapping("/inspection-regulation/content")
    @PreAuthorize("@ss.hasPermission('mes:pro-production-release:query')")
    public ResponseEntity<byte[]> inspectionContent(
            @RequestParam("applicationId") Long applicationId, @RequestParam("taskId") Long taskId) throws Exception {
        var file = regulations.preview(SecurityFrameworkUtils.getLoginUserId(), applicationId, taskId);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM).body(preview.previewContent(file));
    }

    @GetMapping("/process-sop/metadata")
    @PreAuthorize("@ss.hasPermission('mes:pro-production-release:query')")
    public CommonResult<DccControlledFilePreviewMetadataRespVO> sopMetadata(
            @RequestParam("applicationId") Long applicationId, @RequestParam("eventId") Long eventId,
            HttpServletRequest request) {
        return CommonResult.success(preview.metadata(
                sops.preview(SecurityFrameworkUtils.getLoginUserId(), applicationId, eventId), request));
    }

    @GetMapping("/process-sop/content")
    @PreAuthorize("@ss.hasPermission('mes:pro-production-release:query')")
    public ResponseEntity<byte[]> sopContent(
            @RequestParam("applicationId") Long applicationId, @RequestParam("eventId") Long eventId) throws Exception {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM).body(preview.previewContent(
                sops.preview(SecurityFrameworkUtils.getLoginUserId(), applicationId, eventId)));
    }

    @GetMapping("/audit/page")
    @PreAuthorize("@ss.hasPermission('mes:pro-production-release:query')")
    public CommonResult<PageResult<GxpAuditEventRespVO>> auditPage(
            @Valid GxpAuditEventPageReqVO reqVO,
            @RequestParam("applicationId") Long applicationId) {
        var orderDetail = service.get(SecurityFrameworkUtils.getLoginUserId(), applicationId);
        return CommonResult.success(MesGxpAuditControllerSupport.toPage(gxpAuditQueryService.page(
                MesGxpAuditControllerSupport.toQuery(reqVO, "ACTIVE_ORDER",
                        orderDetail.detail().getActiveOrderId()))));
    }

    @GetMapping("/audit/get")
    @PreAuthorize("@ss.hasPermission('mes:pro-production-release:query')")
    public CommonResult<GxpAuditEventRespVO> auditGet(
            @RequestParam("applicationId") Long applicationId,
            @RequestParam("eventId") Long eventId) {
        var orderDetail = service.get(SecurityFrameworkUtils.getLoginUserId(), applicationId);
        var event = gxpAuditQueryService.get(eventId);
        if (event == null) {
            return CommonResult.success(null);
        }
        var relations = gxpAuditQueryService.listRelations(eventId);
        if (!MesGxpAuditControllerSupport.containsRelation(
                relations, "ACTIVE_ORDER", orderDetail.detail().getActiveOrderId())) {
            return CommonResult.success(null);
        }
        return CommonResult.success(MesGxpAuditControllerSupport.toResponse(event, relations));
    }

    public record Result(MesTeamLeaderActiveOrderDetailRespVO detail,
                         List<MesKingdeeProductionMaterialListRespVO> productionMaterialLists,
                         List<MesOrderException> orderExceptions,
                         List<MesPqcReleaseRegulationService.Link> inspectionRegulations,
                         List<MesPqcReleaseSopService.Link> processSops) {}
}
