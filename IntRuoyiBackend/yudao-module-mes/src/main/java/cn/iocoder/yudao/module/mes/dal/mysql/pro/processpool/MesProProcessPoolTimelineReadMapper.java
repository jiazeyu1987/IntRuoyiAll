package cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool;

import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelineDetailRespVO.PqcProcessSubmission;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelinePageReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.feedback.MesProFeedbackMaterialDO;
import org.apache.ibatis.annotations.Mapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Set;

@Mapper
public interface MesProProcessPoolTimelineReadMapper {

    Long selectPqcReviewOrderCount(@Param("reqVO") ProcessPoolTimelinePageReqVO reqVO, @Param("ew") Wrapper<?> filters);

    List<cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesPqcReviewOrderRespVO> selectPqcReviewOrderPage(
            @Param("reqVO") ProcessPoolTimelinePageReqVO reqVO, @Param("ew") Wrapper<?> filters);

    Long selectTimelineCount(@Param("reqVO") ProcessPoolTimelinePageReqVO reqVO, @Param("ew") Wrapper<?> filters);

    List<ProcessPoolTimelineEventReadDO> selectTimelinePage(@Param("reqVO") ProcessPoolTimelinePageReqVO reqVO, @Param("ew") Wrapper<?> filters);

    ProcessPoolTimelineEventReadDO selectTimelineDetailById(@Param("id") Long id);

    List<ProcessPoolTimelineSignatureReadDO> selectSignaturesByEventIds(@Param("eventIds") List<Long> eventIds);

    List<ProcessPoolTimelineEventReadDO> selectProductionOrderQuantitiesByEventIds(
            @Param("eventIds") List<Long> eventIds);

    List<PqcProcessSubmission> selectPqcProcessSubmissions(@Param("eventId") Long eventId,
                                                            @Param("activeOrderId") Long activeOrderId,
                                                            @Param("allowedIds") Set<Long> allowedIds,
                                                            @Param("history") boolean history);

    List<ProcessPoolTimelineEventReadDO> selectPqcSubmissionGroupPayloadsByGroupIds(
            @Param("groupIds") List<String> groupIds, @Param("currentReview") boolean currentReview);

    List<ProcessPoolTimelineReportAllocationReadDO> selectReportAllocationsByEventIds(
            @Param("eventIds") List<Long> eventIds);

    List<MesProFeedbackMaterialDO> selectFeedbackMaterialsByFeedbackIds(@Param("feedbackIds") List<Long> feedbackIds);

}
