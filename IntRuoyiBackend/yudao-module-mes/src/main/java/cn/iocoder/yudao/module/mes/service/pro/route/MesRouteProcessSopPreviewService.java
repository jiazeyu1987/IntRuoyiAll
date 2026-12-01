package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.hutool.core.util.URLUtil;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePreviewMetadataRespVO;
import cn.iocoder.yudao.module.dcc.service.file.DccRequestAuditContext;
import cn.iocoder.yudao.module.dcc.service.filepreview.DccOnlineFilePreviewService;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.infra.service.file.access.FileDirectLinkAccessContext;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

/** 读取当前查看版本的 SOP；刚上传尚未保存的文件仅允许上传人预览。 */
@Service
public class MesRouteProcessSopPreviewService {
    private static final Pattern SYSTEM_FILE = Pattern.compile("^/admin-api/infra/file/(\\d+)/get/(.+)$");
    @Resource private MesProRouteProcessFlowService flowService;
    @Resource private FileMapper fileMapper;
    @Resource private FileService fileService;
    @Resource private DccOnlineFilePreviewService previewService;

    public FileDO requireFile(Long routeId, Long routeVersionId, Long routeProcessId, String fileUrl,
                              HttpServletRequest request) {
        if (fileUrl == null || fileUrl.isBlank() || fileUrl.length() > 2048) {
            throw invalidParamException("SOP 文件地址无效");
        }
        var node = flowService.getGraph(routeId, routeVersionId).getNodes().stream()
                .filter(item -> Objects.equals(item.getRouteProcessId(), routeProcessId)).findFirst()
                .orElseThrow(() -> invalidParamException("当前版本不存在该工序"));
        // 只解析系统文件记录，不由服务器请求任意外部 URL。
        var matcher = SYSTEM_FILE.matcher(URI.create(fileUrl).getRawPath());
        if (!matcher.matches()) throw invalidParamException("SOP 在线阅读需要系统上传的文件地址");
        Long configId = Long.valueOf(matcher.group(1));
        String path = URLUtil.decode(matcher.group(2), StandardCharsets.UTF_8, false);
        FileDO file = fileMapper.selectOne(FileDO::getConfigId, configId, FileDO::getPath, path);
        if (file == null) throw invalidParamException("SOP 文件不存在");
        boolean savedBinding = Objects.equals(node.getSopFileUrl(), fileUrl);
        boolean ownUpload = path.startsWith("mes/route-sop/")
                && getLoginUserId() != null && Objects.equals(file.getCreator(), String.valueOf(getLoginUserId()));
        if (!savedBinding && !ownUpload) throw invalidParamException("文件未绑定到当前版本工序，且不是本人上传的 SOP");
        fileService.validateDirectLinkAllowed(configId, path, FileDirectLinkAccessContext.from(request));
        return file;
    }

    public DccControlledFilePreviewMetadataRespVO metadata(Long routeId, Long routeVersionId,
            Long routeProcessId, String fileUrl, HttpServletRequest request) {
        FileDO file = requireFile(routeId, routeVersionId, routeProcessId, fileUrl, request);
        return previewService.getPreviewMetadata(getLoginUserId(), file.getId(),
                DccRequestAuditContext.from(request, null));
    }

    public byte[] content(FileDO file) throws Exception {
        byte[] bytes = fileService.getFileContent(file.getConfigId(), file.getPath());
        if (bytes == null || bytes.length == 0) throw invalidParamException("SOP 文件内容为空或不存在");
        return bytes;
    }
}
