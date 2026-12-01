package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderDetailRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseDecisionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseDecisionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import java.util.List;
import java.util.LinkedHashMap;

@Component
@RequiredArgsConstructor
public class MesReleasedOpinionFieldProvider implements MesReleasedCorrectionFieldProvider {
    private final MesProEdhrReleaseDecisionMapper decisions;

    @Override
    public List<MesReleasedCorrectionField> fields(Long batchId, MesTeamLeaderActiveOrderDetailRespVO view) {
        return decisions.selectList(new LambdaQueryWrapperX<MesProEdhrReleaseDecisionDO>()
                .eq(MesProEdhrReleaseDecisionDO::getBatchExecutionId, batchId)
                .eq(MesProEdhrReleaseDecisionDO::getDecisionStatus, "RELEASED")
                .orderByAsc(MesProEdhrReleaseDecisionDO::getId)).stream().map(row -> {
            String key = "releaseDecision:" + row.getId();
            return new MesReleasedCorrectionField("{\"scope\":\"releaseOpinion\",\"decisionId\":" + row.getId() + "}",
                    "放行意见", "上市放行意见补充更正 #" + row.getId(), "text", row.getApprovalOpinion(),
                    List.of(), null, true, "放行意见补充更正须重新复核，原签署意见保留。",
                    value -> {
                        if (!(value instanceof String text) || text.isBlank() || text.length() > 2000)
                            throw ServiceExceptionUtil.invalidParamException("补充意见必须为 1 至 2000 个字符。");
                    }, value -> {
                        if (view.getReleasedOpinionCorrections() == null)
                            view.setReleasedOpinionCorrections(new LinkedHashMap<>());
                        view.getReleasedOpinionCorrections().put(key, (String) value);
                    });
        }).toList();
    }
}
