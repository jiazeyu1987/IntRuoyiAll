package cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo;

import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderDetail.InternalSubmission;

public record MesTeamLeaderInternalSubmissionRespVO(String workOrderCode, String batchCode,
                                                    String processName, InternalSubmission submission) {}
