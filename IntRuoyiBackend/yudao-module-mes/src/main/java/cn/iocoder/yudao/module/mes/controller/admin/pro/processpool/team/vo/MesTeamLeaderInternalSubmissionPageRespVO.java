package cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;

@Getter
public class MesTeamLeaderInternalSubmissionPageRespVO {
    private final List<MesTeamLeaderInternalSubmissionRespVO> list;
    private final List<Summary> groups;
    private final long total;
    private final Summary summary;
    private final List<Option> options;

    public MesTeamLeaderInternalSubmissionPageRespVO(List<MesTeamLeaderInternalSubmissionRespVO> list,
            List<Summary> groups, long total, Summary summary, List<Option> options) {
        this.list = list;
        this.groups = groups;
        this.total = total;
        this.summary = summary;
        this.options = options;
    }

    @Getter
    @Setter
    public static class Summary {
        private String employeeKey;
        private String stepName;
        private String period;
        private long reportCount;
        private BigDecimal outputQuantity;
        private BigDecimal lossQuantity;
    }

    @Getter
    @Setter
    public static class Option {
        private String employeeKey;
        private String signerName;
        private String stepName;
    }
}
