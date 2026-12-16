package cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo;

import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesSubmissionReviewExpectedContext;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.experimental.Accessors;

@Schema(description = "管理后台 - MES 班组长生产报工批准 Request VO")
@Data
@Accessors(chain = true)
public class MesTeamLeaderProductionReportApproveReqVO {

    @Schema(description = "工序池提交事件编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1001")
    @NotNull
    private Long eventId;

    @NotNull
    private MesSubmissionReviewExpectedContext expectedReview;

    @Schema(description = "班组长类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "PRODUCTION")
    @NotBlank
    private String leaderType;

    @Schema(description = "复核说明", example = "报工已核对")
    private String reviewRemark;

    @Schema(description = "电子签名密码", example = "******")
    @NotBlank(message = "电子签名密码不能为空")
    private String signaturePassword;

    @Schema(description = "客户端读取的报工状态版本", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "报工状态已变化，请刷新列表后重新批准")
    private Integer expectedVersion;

    @Schema(description = "请求幂等键", example = "report-1001-uuid")
    private String idempotencyKey;
}
