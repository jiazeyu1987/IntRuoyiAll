package cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool;

import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderInternalSubmissionPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderInternalSubmissionPageRespVO.Option;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderInternalSubmissionPageRespVO.Summary;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelineDetailRespVO.PqcProcessSubmission;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelinePageReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.feedback.MesProFeedbackMaterialDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.annotations.Mapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Set;

@Mapper
public interface MesProProcessPoolTimelineReadMapper {

    @Getter
    @Setter
    class InternalSubmissionRow extends MesProProcessPoolEventDO {
        private Long activeOrderId;
        private String workOrderCode;
        private String batchCode;
        private String processName;
    }

    IPage<InternalSubmissionRow> selectInternalSubmissionPage(IPage<InternalSubmissionRow> page,
            @Param("processIds") Set<Long> processIds, @Param("query") MesTeamLeaderInternalSubmissionPageReqVO query);

    List<Summary> selectInternalSubmissionStats(IPage<Summary> page, @Param("processIds") Set<Long> processIds,
            @Param("query") MesTeamLeaderInternalSubmissionPageReqVO query,
            @Param("view") MesTeamLeaderInternalSubmissionPageReqVO.View view);

    List<Option> selectInternalSubmissionOptions(@Param("processIds") Set<Long> processIds);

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
