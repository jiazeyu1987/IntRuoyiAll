package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderDetailRespVO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderDossierFileMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import java.util.*;

@Component @RequiredArgsConstructor
public class MesReleasedAttachmentFieldProvider implements MesReleasedCorrectionFieldProvider {
    public static final Set<String> CATEGORIES = Set.of("INCOMING_INSPECTION_FILE", "STERILIZATION_FILE", "FINISHED_PRODUCT_FILE", "OTHER_FILE");
    private final MesProcessPoolActiveOrderDossierFileMapper originals;
    private final MesReleasedAttachmentFileMapper files;
    public static String identity(String category, Long source) {
        return "{\"scope\":\"attachment\",\"category\":\"" + category + "\",\"sourceAttachmentId\":" + source + "}";
    }
    @Override public List<MesReleasedCorrectionField> fields(Long batchId, MesTeamLeaderActiveOrderDetailRespVO view) {
        List<MesReleasedCorrectionField> result = new ArrayList<>();
        for (String category : new TreeSet<>(CATEGORIES)) result.add(field(batchId, view, category, 0L, null));
        for (var source : originals.selectListByActiveOrderId(view.getActiveOrderId())) {
            if (CATEGORIES.contains(source.getCategoryKey())) {
                Map<String,Object> original = new LinkedHashMap<>();
                original.put("fileId", source.getFileId());
                original.put("fileName", source.getFileName());
                original.put("sha256", source.getSha256());
                result.add(field(batchId, view, source.getCategoryKey(), source.getId(), original));
            }
        }
        return result;
    }
    private MesReleasedCorrectionField field(Long batchId, MesTeamLeaderActiveOrderDetailRespVO view, String category, Long source, Object original) {
        String identity = identity(category, source);
        return new MesReleasedCorrectionField(identity, "人工上传资料", category + (source == 0 ? " 补充文件" : " 替换版本 #" + source), "file", original,
                List.of(), null, true, "资料文件版本变化须重新复核；原文件永久保留。", value -> {
                    if (!(value instanceof Map<?,?> map) || !(map.get("attachmentVersionId") instanceof Number number))
                        throw ServiceExceptionUtil.invalidParamException("请选择本批次更正上传的新文件版本。");
                    var row = files.selectById(number.longValue());
                    if (row == null || !Objects.equals(row.getTenantId(), cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId())
                            || !Objects.equals(row.getBatchId(), batchId) || !Objects.equals(row.getActiveOrderId(), view.getActiveOrderId())
                            || !Objects.equals(row.getCategoryKey(), category) || !Objects.equals(row.getSourceAttachmentId(), source)
                            || !Objects.equals(row.getActorId(), SecurityFrameworkUtils.getLoginUserId())
                            || map.size() != 1)
                        throw ServiceExceptionUtil.invalidParamException("文件版本归属与当前批次、上传人或替换对象不一致。");
                }, value -> {
                    if (view.getReleasedAttachmentCorrections() == null) view.setReleasedAttachmentCorrections(new LinkedHashMap<>());
                    view.getReleasedAttachmentCorrections().put(identity, value);
                });
    }
}
