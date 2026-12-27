package cn.iocoder.yudao.module.mes.dal.mysql.pro.feedback;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.feedback.MesProFeedbackApprovalEventDO;
import org.apache.ibatis.annotations.Mapper;
import java.util.List;
@Mapper
public interface MesProFeedbackApprovalEventMapper extends BaseMapperX<MesProFeedbackApprovalEventDO> {
    default List<MesProFeedbackApprovalEventDO> selectByFeedbackId(Long feedbackId) {
        return selectList(new LambdaQueryWrapperX<MesProFeedbackApprovalEventDO>()
                .eq(MesProFeedbackApprovalEventDO::getFeedbackId, feedbackId)
                .orderByAsc(MesProFeedbackApprovalEventDO::getId));
    }
}
