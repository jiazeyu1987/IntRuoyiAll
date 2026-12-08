package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

public interface MesTeamLeaderActiveOrderReleaseLossSourceReader {
    String DETERMINATION_MODE = "APPROVED_PRODUCTION_LOSS_V1";

    MesTeamLeaderActiveOrderReleaseLossSourceReadResult readOnly(
            MesTeamLeaderActiveOrderReleaseLossReportPlanCommand command);

    MesTeamLeaderActiveOrderReleaseLossSourceReadResult read(
            MesTeamLeaderActiveOrderReleaseLossReportPlanCommand command);
}
