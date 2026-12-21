package cn.iocoder.yudao.module.mes.controller.admin.pro.productionrelease;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseRehearsalService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseRehearsalService.Item;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseRehearsalService.Stage;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/mes/pro/production-release/rehearsal")
@RequiredArgsConstructor
public class MesReleaseRehearsalController {
    private final MesReleaseRehearsalService service;
    private static final String PQC = "@ss.hasPermission('mes:pro-production-release:pqc-approve')";
    private static final String MARKET = "@ss.hasPermission('mes:pro-edhr-release:approve')";

    public record SignRequest(@NotNull @Positive Long applicationId, @NotNull @Positive Integer version,
                              @NotNull @Positive Long pqcReleaseWorkTaskId, @NotNull @Positive Long batchExecutionId,
                              @NotBlank String signaturePassword, @Size(max = 4000) String approvalOpinion) {
        @Override public String toString() { return "SignRequest[applicationId=" + applicationId + "]"; }
    }

    @GetMapping("/enabled")
    @PreAuthorize(PQC + " or " + MARKET)
    public CommonResult<Boolean> enabled() {
        return success(service.enabled(getLoginUserId()));
    }

    @GetMapping("/pqc")
    @PreAuthorize(PQC)
    public CommonResult<List<Item>> production() {
        return success(service.list(getLoginUserId(), Stage.PQC));
    }

    @GetMapping("/market")
    @PreAuthorize(MARKET)
    public CommonResult<List<Item>> market() {
        return success(service.list(getLoginUserId(), Stage.MARKET));
    }

    @PostMapping("/pqc")
    @ApiAccessLog(requestEnable = false)
    @PreAuthorize(PQC)
    public CommonResult<Item> signProduction(@Valid @RequestBody SignRequest req) {
        return success(service.sign(getLoginUserId(), Stage.PQC, req.applicationId(), req.version(),
                req.pqcReleaseWorkTaskId(), req.batchExecutionId(), req.signaturePassword(), req.approvalOpinion()));
    }

    @PostMapping("/market")
    @ApiAccessLog(requestEnable = false)
    @PreAuthorize(MARKET)
    public CommonResult<Item> signMarket(@Valid @RequestBody SignRequest req) {
        return success(service.sign(getLoginUserId(), Stage.MARKET, req.applicationId(), req.version(),
                req.pqcReleaseWorkTaskId(), req.batchExecutionId(), req.signaturePassword(), req.approvalOpinion()));
    }
}
