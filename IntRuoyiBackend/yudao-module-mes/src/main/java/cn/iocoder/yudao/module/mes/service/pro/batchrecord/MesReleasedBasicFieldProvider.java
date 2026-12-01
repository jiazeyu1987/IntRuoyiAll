package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderDetailRespVO;
import org.springframework.stereotype.Component;

import java.util.List;

/** UDI corrections belong to the released batch, never to the original active order. */
@Component
public class MesReleasedBasicFieldProvider implements MesReleasedCorrectionFieldProvider {
    @Override
    public List<MesReleasedCorrectionField> fields(Long batchId, MesTeamLeaderActiveOrderDetailRespVO view) {
        return List.of(new MesReleasedCorrectionField(
                "{\"scope\":\"basic\",\"field\":\"udiControlDocumentNo\"}",
                "基本信息", "UDI 编号", "text", view.getUdiControlDocumentNo(), List.of(), null,
                true, "UDI 编号更正影响产品追溯，须重新复核。",
                value -> {
                    if (!(value instanceof String text) || text.isBlank() || text.length() > 128) {
                        throw ServiceExceptionUtil.invalidParamException("UDI 编号必须为 1 至 128 个字符。");
                    }
                }, value -> view.setUdiControlDocumentNo((String) value)));
    }
}
