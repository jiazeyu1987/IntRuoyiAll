package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderInternalSubmissionPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderInternalSubmissionPageRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderSubmissionPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelineDetailRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo.ProcessPoolTimelineEventRespVO;

public interface MesTeamLeaderWorkbenchService {

    MesTeamLeaderInternalSubmissionPageRespVO getInternalSubmissionPage(
            Long leaderUserId, MesTeamLeaderInternalSubmissionPageReqVO page);

    PageResult<cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesPqcReviewOrderRespVO> getPqcReviewOrderPage(
            Long leaderUserId, cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesPqcReviewOrderPageReqVO reqVO);

    PageResult<ProcessPoolTimelineEventRespVO> getSubmissionPage(Long leaderUserId, String leaderType,
                                                                 MesTeamLeaderSubmissionPageReqVO reqVO);

    void deleteOrphanSubmission(Long leaderUserId, Long eventId);

    ProcessPoolTimelineDetailRespVO getSubmissionDetail(Long leaderUserId, String leaderType, Long eventId);

    ProcessPoolTimelineDetailRespVO getPqcProcessDetail(Long leaderUserId, Long eventId, boolean history);
}
