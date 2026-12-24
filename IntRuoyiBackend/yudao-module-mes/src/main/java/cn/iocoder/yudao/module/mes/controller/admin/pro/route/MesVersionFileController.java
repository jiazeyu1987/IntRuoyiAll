package cn.iocoder.yudao.module.mes.controller.admin.pro.route;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePreviewMetadataRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.MesVersionFile;
import cn.iocoder.yudao.module.mes.service.pro.route.MesRouteProcessSopPreviewService;
import cn.iocoder.yudao.module.mes.service.pro.route.MesVersionFileService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/mes/version-file")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class MesVersionFileController {
    private final MesVersionFileService service;
    private final MesRouteProcessSopPreviewService preview;

    @PostMapping("/upload")
    public CommonResult<MesVersionFile> upload(@RequestParam("kind") String kind,
                                               @RequestParam("file") MultipartFile file) throws IOException {
        return success(service.upload(kind, file));
    }

    @GetMapping("/list")
    public CommonResult<List<MesVersionFileService.Row>> list(@RequestParam("projectId") Long projectId,
                                                             @RequestParam("history") boolean history) {
        return success(service.list(projectId, history));
    }

    @GetMapping("/metadata")
    public CommonResult<DccControlledFilePreviewMetadataRespVO> metadata(
            @RequestParam("kind") String kind, @RequestParam("fileId") String fileId,
            @RequestParam(value = "versionId", required = false) Long versionId,
            @RequestParam(value = "projectId", required = false) Long projectId, HttpServletRequest request) {
        return success(preview.metadata(service.read(kind, versionId, fileId, projectId, false), request));
    }

    @GetMapping("/content")
    public ResponseEntity<byte[]> content(@RequestParam("kind") String kind, @RequestParam("fileId") String fileId,
            @RequestParam(value = "versionId", required = false) Long versionId,
            @RequestParam(value = "projectId", required = false) Long projectId,
            @RequestParam(value = "download", defaultValue = "false") boolean download) throws Exception {
        var file = service.read(kind, versionId, fileId, projectId, download);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(download ? preview.content(file) : preview.previewContent(file));
    }
}
