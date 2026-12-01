package cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.util.List;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
@RestController @RequiredArgsConstructor
@RequestMapping("/mes/pro/edhr/released-record-corrections")
public class MesReleasedAttachmentController {
    private final MesReleasedAttachmentService service;
    @GetMapping("/attachment-versions")
    @org.springframework.security.access.prepost.PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:query')")
    public CommonResult<List<MesReleasedAttachmentFileDO>> versions(@RequestParam("batchId") Long batchId) {
        return success(service.versions(batchId));
    }
    @PostMapping("/attachment-upload")
    @org.springframework.security.access.prepost.PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:query') and @ss.hasPermission('mes:pro-edhr-release:approve')")
    public CommonResult<Boolean> upload(@RequestParam("batchId") Long batchId, @RequestParam("activeOrderId") Long activeOrderId,
            @RequestParam("categoryKey") String categoryKey, @RequestParam("sourceAttachmentId") Long sourceAttachmentId, @RequestParam("revision") Integer revision,
            @RequestParam("reason") String reason, @RequestParam("password") String password, @RequestParam("file") MultipartFile file) throws IOException {
        service.upload(batchId, activeOrderId, categoryKey, sourceAttachmentId, revision, reason, password,
                file.getOriginalFilename(), file.getContentType(), file.getBytes());
        return success(true);
    }
}
