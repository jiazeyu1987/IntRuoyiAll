package cn.iocoder.yudao.module.bpm.approval.service.signature;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskReviewContext.Handwriting;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.infra.service.file.VersionFilePaths;
import cn.iocoder.yudao.module.infra.service.file.access.FileDirectLinkAccessContext;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** A hand-drawn task attachment is independent of the signer's registered signature image. */
@Service
@RequiredArgsConstructor
public class BpmHandwrittenSignatureService {
    private static final Pattern UPLOAD_URL = Pattern.compile("/admin-api/infra/file/([1-9][0-9]*)/get/([^?#]+)");
    private final FileMapper fileMapper;
    private final FileService fileService;

    public Handwriting capture(Long actorId, String url) {
        var match = UPLOAD_URL.matcher(url);
        if (actorId == null || !match.matches()) {
            throw invalidParamException("请使用本次上传的手写签名");
        }
        Long configId = Long.valueOf(match.group(1));
        String path = UriUtils.decode(match.group(2), StandardCharsets.UTF_8);
        VersionFilePaths.requireOrdinary(path);
        FileDO file = fileMapper.selectOne(new LambdaQueryWrapper<FileDO>()
                .eq(FileDO::getConfigId, configId).eq(FileDO::getPath, path)
                .eq(FileDO::getCreator, actorId.toString()));
        if (file == null || !path.equals(file.getPath()) || !"image/png".equals(file.getType())) {
            throw invalidParamException("未找到本人上传的手写签名图片");
        }
        fileService.validateDirectLinkAllowed(configId, path, FileDirectLinkAccessContext.from(ServletUtils.getRequest()));
        byte[] bytes;
        try {
            bytes = fileService.getFileContent(configId, path);
        } catch (Exception ex) {
            throw new IllegalStateException("读取手写签名失败", ex);
        }
        if (bytes == null || bytes.length == 0 || file.getSize() == null || bytes.length != file.getSize()) {
            throw invalidParamException("手写签名文件内容不完整，请重新签名");
        }
        return new Handwriting(file.getId(), DigestUtil.sha256Hex(bytes));
    }
}
