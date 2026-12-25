package cn.iocoder.yudao.module.mes.controller.admin.qc.sampling;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingTable;
import cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingTable.InspectionLevel;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Min;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - MES 抽样对照表")
@RestController
@RequestMapping("/mes/qc/sampling")
@Validated
public class MesQcSamplingController {

    @GetMapping("/table")
    @Operation(summary = "获取GB/T 2828.1表1的正常一次名义样本量对照表")
    @PreAuthorize("@ss.hasAnyPermissions('mes:qc-template:query','form:parser:query')"
            + " or (@ss.hasPermission('mes:pro-feedback:query')"
            + " and @ss.hasAnyRoles('pqc_permission', 'pqc_leader_permission', 'pqc_packaging_leader_permission'))")
    public CommonResult<List<MesQcSamplingTable.Row>> table() {
        return success(MesQcSamplingTable.rows());
    }

    @GetMapping("/lookup")
    @Operation(summary = "按总数量和检验水平查询字码及正常一次名义样本量",
            description = "查询批量和检验水平对应的原始字码及名义样本量；PQC实际应检数还会按发布规程中的AQL执行表2-A箭头调整。")
    @PreAuthorize("@ss.hasAnyPermissions('mes:qc-template:query','form:parser:query')")
    public CommonResult<MesQcSamplingTable.LookupResult> lookup(
            @Parameter(description = "总数量，不小于2的整数", required = true, example = "3000")
            @RequestParam("totalQuantity") @Min(value = 2, message = "总数量必须为不小于2的整数") long totalQuantity,
            @Parameter(description = "检验水平：S1/S2/S3/S4/I/II/III", required = true, example = "II")
            @RequestParam("inspectionLevel") InspectionLevel inspectionLevel) {
        return success(MesQcSamplingTable.lookup(totalQuantity, inspectionLevel));
    }
}
