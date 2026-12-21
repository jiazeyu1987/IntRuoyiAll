package cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool;

import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelinePageReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.feedback.MesProFeedbackMaterialDO;
import org.apache.ibatis.annotations.Mapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface MesProProcessPoolTimelineReadMapper {

    Long selectTimelineCount(@Param("reqVO") ProcessPoolTimelinePageReqVO reqVO, @Param("ew") Wrapper<?> filters);

    List<ProcessPoolTimelineEventReadDO> selectTimelinePage(@Param("reqVO") ProcessPoolTimelinePageReqVO reqVO, @Param("ew") Wrapper<?> filters);

    ProcessPoolTimelineEventReadDO selectTimelineDetailById(@Param("id") Long id);

    List<ProcessPoolTimelineEventReadDO> selectProductionOrderQuantitiesByEventIds(
            @Param("eventIds") List<Long> eventIds);

    List<ProcessPoolTimelineEventReadDO> selectPqcSubmissionGroupPayloadsByGroupIds(
            @Param("groupIds") List<String> groupIds, @Param("currentReview") boolean currentReview);

    List<ProcessPoolTimelineReportAllocationReadDO> selectReportAllocationsByEventIds(
            @Param("eventIds") List<Long> eventIds);

    List<MesProFeedbackMaterialDO> selectFeedbackMaterialsByFeedbackIds(@Param("feedbackIds") List<Long> feedbackIds);

}
