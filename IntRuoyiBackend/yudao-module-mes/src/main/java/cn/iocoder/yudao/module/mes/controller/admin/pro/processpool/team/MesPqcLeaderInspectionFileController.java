package cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePreviewMetadataRespVO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionFileService;
import cn.iocoder.yudao.module.mes.service.pro.route.MesRouteProcessSopPreviewService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/mes/pro/process-pool/team-leader/submission/inspection-regulation")
@RequiredArgsConstructor
@PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:query')")
public class MesPqcLeaderInspectionFileController {
    private final MesPqcInspectionFileService inspections;
    private final MesRouteProcessSopPreviewService preview;

    @GetMapping("/metadata")
    public CommonResult<DccControlledFilePreviewMetadataRespVO> metadata(
            @RequestParam("eventId") Long eventId, @RequestParam("history") boolean history,
            @RequestParam("taskId") Long taskId, HttpServletRequest request) {
        var file = inspections.leaderPreview(SecurityFrameworkUtils.getLoginUserId(), eventId, history, taskId);
        return CommonResult.success(preview.metadata(file, request));
    }

    @GetMapping("/content")
    public ResponseEntity<byte[]> content(@RequestParam("eventId") Long eventId, @RequestParam("history") boolean history,
                                          @RequestParam("taskId") Long taskId) throws Exception {
        var file = inspections.leaderPreview(SecurityFrameworkUtils.getLoginUserId(), eventId, history, taskId);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM).body(preview.previewContent(file));
    }
}
