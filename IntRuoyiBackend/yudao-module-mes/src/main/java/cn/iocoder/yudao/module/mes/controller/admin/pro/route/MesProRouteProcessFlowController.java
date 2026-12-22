package cn.iocoder.yudao.module.mes.controller.admin.pro.route;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePreviewMetadataRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flow.MesProRouteProcessFlowGraphRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flow.MesProRouteProcessFlowSaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flow.MesProRouteProcessFlowValidationRespVO;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteProcessFlowService;
import cn.iocoder.yudao.module.mes.service.pro.route.MesRouteProcessSopPreviewService;
import cn.iocoder.yudao.module.mes.service.pro.route.MesRouteSopLibraryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - MES 工艺路线工序流转关系图")
@RestController
@RequestMapping("/mes/pro/route-process-flow")
@Validated
public class MesProRouteProcessFlowController {

    @Resource
    private MesProRouteProcessFlowService flowService;

    @Resource
    private MesRouteProcessSopPreviewService sopPreviewService;

    @Resource
    private MesRouteSopLibraryService library;

    @GetMapping("/sop-library")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<List<MesRouteSopLibraryService.Row>> listSops(
            @RequestParam(value = "projectId", required = false) Long projectId,
            @RequestParam(value = "routeId", required = false) Long routeId,
            @RequestParam("history") boolean history) {
        return success(library.list(projectId, routeId, history));
    }

    @GetMapping("/sop-library/metadata")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<DccControlledFilePreviewMetadataRespVO> publishedSopMetadata(
            @RequestParam(value = "projectId", required = false) Long projectId,
            @RequestParam(value = "routeId", required = false) Long routeId,
            @RequestParam("versionId") Long versionId, @RequestParam("nodeId") Long nodeId,
            HttpServletRequest request) {
        return success(sopPreviewService.metadata(library.file(projectId, routeId, versionId, nodeId, false, request), request));
    }

    @GetMapping("/sop-library/content")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> publishedSopContent(
            @RequestParam(value = "projectId", required = false) Long projectId,
            @RequestParam(value = "routeId", required = false) Long routeId,
            @RequestParam("versionId") Long versionId, @RequestParam("nodeId") Long nodeId,
            @RequestParam("download") boolean download, HttpServletRequest request) throws Exception {
        var file = library.file(projectId, routeId, versionId, nodeId, download, request);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(download ? sopPreviewService.content(file) : sopPreviewService.previewContent(file));
    }

    @GetMapping("/sop-preview-metadata")
    @Operation(summary = "读取当前工序 SOP 在线阅读配置")
    @PreAuthorize("@ss.hasAnyPermissions('mes:pro-route:query', 'mes:pro-route:update', 'mes:pro-route:schedule-config:query', 'mes:pro-route:batch-record-config:query')")
    public CommonResult<DccControlledFilePreviewMetadataRespVO> sopPreviewMetadata(
            @RequestParam("routeId") Long routeId,
            @RequestParam(value = "routeVersionId", required = false) Long routeVersionId,
            @RequestParam("routeProcessId") Long routeProcessId,
            @RequestParam("fileUrl") String fileUrl, HttpServletRequest request) {
        return success(sopPreviewService.metadata(routeId, routeVersionId, routeProcessId, fileUrl, request));
    }

    @GetMapping("/sop-preview-content")
    @Operation(summary = "读取当前工序 SOP 在线阅读内容")
    @PreAuthorize("@ss.hasAnyPermissions('mes:pro-route:query', 'mes:pro-route:update', 'mes:pro-route:schedule-config:query', 'mes:pro-route:batch-record-config:query')")
    public ResponseEntity<byte[]> sopPreviewContent(
            @RequestParam("routeId") Long routeId,
            @RequestParam(value = "routeVersionId", required = false) Long routeVersionId,
            @RequestParam("routeProcessId") Long routeProcessId,
            @RequestParam("fileUrl") String fileUrl, HttpServletRequest request) throws Exception {
        var file = sopPreviewService.requireFile(routeId, routeVersionId, routeProcessId, fileUrl, request);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(sopPreviewService.previewContent(file));
    }

    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteFullFlowReadinessService readinessService;

    @GetMapping("/full-flow-readiness")
    @Operation(summary = "只读检测固定测试订单从重置到上市放行的条件")
    @PreAuthorize("@ss.hasPermission('mes:pro-route:query')")
    public CommonResult<cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteFullFlowReadinessService.Result> checkFullFlowReadiness(
            @RequestParam("routeId") Long routeId,
            @RequestParam(value = "routeVersionId", required = false) Long routeVersionId) {
        return success(readinessService.check(routeId, routeVersionId,
                cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId()));
    }

    @GetMapping("/get")
    @Operation(summary = "获得工艺路线工序流转关系图")
    @Parameter(name = "routeId", description = "工艺路线编号", required = true)
    @PreAuthorize("@ss.hasAnyPermissions('mes:pro-route:query', 'mes:pro-route:schedule-config:query', 'mes:pro-route:batch-record-config:query')")
    public CommonResult<MesProRouteProcessFlowGraphRespVO> getGraph(
            @RequestParam("routeId") Long routeId,
            @RequestParam(value = "routeVersionId", required = false) Long routeVersionId) {
        return success(flowService.getGraph(routeId, routeVersionId));
    }

    @PostMapping("/validate")
    @Operation(summary = "校验工艺路线工序流转关系图")
    @PreAuthorize("@ss.hasPermission('mes:pro-route:update')")
    public CommonResult<MesProRouteProcessFlowValidationRespVO> validateGraph(
            @Valid @RequestBody MesProRouteProcessFlowSaveReqVO reqVO) {
        return success(flowService.validateGraph(reqVO));
    }

    @PostMapping("/save")
    @Operation(summary = "保存工艺路线工序流转关系图")
    @PreAuthorize("@ss.hasPermission('mes:pro-route:update')")
    public CommonResult<MesProRouteProcessFlowValidationRespVO> saveGraph(
            @Valid @RequestBody MesProRouteProcessFlowSaveReqVO reqVO) {
        return success(flowService.saveGraph(reqVO));
    }

}
