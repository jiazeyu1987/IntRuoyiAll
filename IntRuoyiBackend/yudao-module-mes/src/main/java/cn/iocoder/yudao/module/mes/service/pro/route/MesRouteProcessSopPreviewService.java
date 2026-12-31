package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.hutool.core.util.URLUtil;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePreviewMetadataRespVO;
import cn.iocoder.yudao.module.dcc.enums.DccControlledFilePreviewKindEnum;
import cn.iocoder.yudao.module.dcc.service.file.DccRequestAuditContext;
import cn.iocoder.yudao.module.dcc.service.filepreview.DccOnlineFilePreviewService;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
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
    @Resource private MesProRouteVersionMapper versions;
    @Resource private FileMapper fileMapper;
    @Resource private FileService fileService;
    @Resource private DccOnlineFilePreviewService previewService;

    public FileDO requireFile(Long routeId, Long routeVersionId, Long routeProcessId, String fileUrl,
                              HttpServletRequest request) {
        if (fileUrl == null || fileUrl.isBlank() || fileUrl.length() > 2048) {
            throw invalidParamException("SOP 文件地址无效");
        }
        var node = flowService.getGraph(routeId, routeVersionId).getNodes().stream()
                .filter(item -> Objects.equals(item.getRouteProcessId(), routeProcessId)).findFirst();
        if (node.isEmpty() && (routeProcessId == null || routeProcessId >= 0)) {
            throw invalidParamException("当前版本不存在该工序");
        }
        FileDO file = resolveSystemFile(fileUrl);
        if (node.isEmpty() || !Objects.equals(node.get().getSopFileUrl(), fileUrl)) {
            // 新增工序在首次保存前只存在于前端，用负编号标识。未绑定的原件仅能在本人编辑草稿时预览。
            if (!ownUpload(file) || routeVersionId == null) {
                throw invalidParamException("文件未绑定到当前版本工序，且不是本人在草稿中上传的 SOP");
            }
            var draft = versions.selectById(routeVersionId);
            if (draft == null || !Objects.equals(routeId, draft.getRouteId()) || !Boolean.FALSE.equals(draft.getActive())
                    || !MesProRouteVersionLifecycleServiceImpl.STATUS_DRAFT.equals(draft.getLifecycleStatus())) {
                throw invalidParamException("未绑定的 SOP 仅可在当前流程的候选草稿中预览");
            }
        }
        return authorize(file, request);
    }

    static boolean ownUpload(FileDO file) {
        return file.getPath().startsWith("mes/route-sop/") && getLoginUserId() != null
                && Objects.equals(file.getCreator(), String.valueOf(getLoginUserId()));
    }

    public DccControlledFilePreviewMetadataRespVO frozenMetadata(String url, HttpServletRequest request) {
        if (url == null || url.isBlank()) throw invalidParamException("该订单工序未绑定 SOP");
        return metadata(authorize(resolveSystemFile(url), request), request);
    }

    /** 调用方必须先校验订单申请及正式报工归属，只传入已冻结工艺节点的地址。 */
    public FileDO submittedSopFile(String url) {
        if (url == null || url.isBlank()) throw invalidParamException("本次生产工序未关联 SOP 原件");
        FileDO file = resolveSystemFile(url);
        if (!file.getPath().startsWith("mes/route-sop/")) throw invalidParamException("工序 SOP 原件不属于工艺文件");
        return file;
    }

    public void requireOwnUpload(String fileUrl) {
        if (!SYSTEM_FILE.matcher(fileUrl).matches()) throw invalidParamException("请使用系统上传返回的 SOP 文件地址");
        FileDO file = resolveSystemFile(fileUrl);
        if (!ownUpload(file)) throw invalidParamException("请使用本人在工艺流程中上传的 SOP 文件");
        if (file.getSize() == null || file.getSize() <= 0 || file.getSize() >= 5 * 1024 * 1024) {
            throw invalidParamException("SOP 文件不能为空，且必须小于 5MB");
        }
    }

    FileDO resolveSystemFile(String fileUrl) {
        // 只解析系统文件记录，不由服务器请求任意外部 URL。
        var matcher = SYSTEM_FILE.matcher(URI.create(fileUrl).getRawPath());
        if (!matcher.matches()) throw invalidParamException("SOP 在线阅读需要系统上传的文件地址");
        Long configId = Long.valueOf(matcher.group(1));
        String path = URLUtil.decode(matcher.group(2), StandardCharsets.UTF_8, false);
        FileDO file = fileMapper.selectOne(FileDO::getConfigId, configId, FileDO::getPath, path);
        if (file == null) throw invalidParamException("SOP 文件不存在");
        return file;
    }

    FileDO authorize(FileDO file, HttpServletRequest request) {
        fileService.validateDirectLinkAllowed(file.getConfigId(), file.getPath(), FileDirectLinkAccessContext.from(request));
        return file;
    }

    public DccControlledFilePreviewMetadataRespVO metadata(Long routeId, Long routeVersionId,
            Long routeProcessId, String fileUrl, HttpServletRequest request) {
        FileDO file = requireFile(routeId, routeVersionId, routeProcessId, fileUrl, request);
        return metadata(file, request);
    }

    public DccControlledFilePreviewMetadataRespVO metadata(FileDO file, HttpServletRequest request) {
        return previewService.getPreviewMetadata(getLoginUserId(), file.getId(),
                DccRequestAuditContext.from(request, null));
    }

    public byte[] previewContent(FileDO file) throws Exception {
        var kind = DccControlledFilePreviewKindEnum.resolve(file.getName(), file.getType());
        if (kind != DccControlledFilePreviewKindEnum.PDF && kind != DccControlledFilePreviewKindEnum.IMAGE) {
            throw invalidParamException("只有 PDF 和图片可以直接读取预览内容，Word 请使用在线阅读");
        }
        return content(file);
    }

    public byte[] content(FileDO file) throws Exception {
        byte[] bytes = fileService.getFileContent(file.getConfigId(), file.getPath());
        if (bytes == null || bytes.length == 0) throw invalidParamException("SOP 文件内容为空或不存在");
        return bytes;
    }
}
