package cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationBatchOptionPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationBatchOptionRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationCreateReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationPageReqVO;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrDeviationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - eDHR偏差管理")
@RestController
@RequestMapping("/mes/pro/edhr-deviation")
@Validated
public class MesProEdhrDeviationController {

    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrDeviationAccessService accessService;

    @Resource
    private MesProEdhrDeviationService deviationService;

    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesDeviationAdministratorService administratorService;

    @GetMapping("/standalone-eligibility")
    @Operation(summary = "检查当前账号独立发起偏差资格")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-deviation:create')")
    public CommonResult<Boolean> getStandaloneEligibility() {
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        return success(administratorService.getCandidates().stream().anyMatch(candidate -> userId.equals(candidate.getId())));
    }

    @GetMapping("/receiver-candidates")
    @Operation(summary = "查询当前租户有效偏差管理员")
    @PreAuthorize("@ss.hasAnyPermissions('mes:pro-edhr-deviation:create', 'mes:pro-process-pool-team-leader:deviation-create')")
    public CommonResult<java.util.List<cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesDeviationAdministratorRespVO>> getReceiverCandidates() {
        return success(administratorService.getCandidates());
    }

    @GetMapping("/batch-options")
    @Operation(summary = "分页查询可关联的正式批记录")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-deviation:create')")
    public CommonResult<PageResult<MesProEdhrDeviationBatchOptionRespVO>> getBatchOptions(
            @Valid MesProEdhrDeviationBatchOptionPageReqVO reqVO) {
        return success(deviationService.getBatchOptions(reqVO));
    }

    @GetMapping("/batch-options-by-active-order")
    @Operation(summary = "按活跃订单解析正式批记录偏差来源")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<java.util.List<MesProEdhrDeviationBatchOptionRespVO>> getBatchOptionsByActiveOrder(
            @jakarta.validation.constraints.NotNull Long activeOrderId) {
        return success(deviationService.getBatchOptionsByActiveOrder(activeOrderId));
    }

    @GetMapping("/order-options")
    @Operation(summary = "分页查询可发起偏差的生产订单")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-deviation:create')")
    public CommonResult<PageResult<cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationOrderOptionRespVO>> getOrderOptions(
            @Valid MesProEdhrDeviationBatchOptionPageReqVO reqVO) {
        return success(deviationService.getOrderOptions(reqVO));
    }

    @PostMapping("/create")
    @Operation(summary = "按生产订单发起偏差")
    @PreAuthorize("@ss.hasPermission('mes:pro-edhr-deviation:create')")
    public CommonResult<MesProEdhrDeviationRespVO> create(
            @Valid @RequestBody MesProEdhrDeviationCreateReqVO reqVO) {
        return success(deviationService.createByWorkOrder(SecurityFrameworkUtils.getLoginUserId(), reqVO));
    }

    @GetMapping("/creation-batch-options-by-active-order")
    @Operation(summary = "生产组长查询本订单可关联的正式批记录")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:deviation-create')")
    public CommonResult<java.util.List<MesProEdhrDeviationBatchOptionRespVO>> getCreationBatchOptionsByActiveOrder(
            @jakarta.validation.constraints.NotNull Long activeOrderId) {
        return success(deviationService.getCreationBatchOptionsByActiveOrder(
                SecurityFrameworkUtils.getLoginUserId(), activeOrderId));
    }

    @PostMapping("/create-by-active-order")
    @Operation(summary = "生产组长针对本订单发起偏差")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:deviation-create')")
    public CommonResult<MesProEdhrDeviationRespVO> createByActiveOrder(
            @org.springframework.web.bind.annotation.RequestParam @jakarta.validation.constraints.NotNull Long activeOrderId,
            @Valid @RequestBody MesProEdhrDeviationCreateReqVO reqVO) {
        reqVO.setActiveOrderId(activeOrderId);
        return success(deviationService.create(SecurityFrameworkUtils.getLoginUserId(), reqVO));
    }

    @GetMapping("/page")
    @Operation(summary = "分页查询偏差")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<PageResult<MesProEdhrDeviationRespVO>> getPage(
            @Valid MesProEdhrDeviationPageReqVO reqVO) {
        return success(deviationService.getPage(reqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获取偏差详情")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<MesProEdhrDeviationRespVO> get(@jakarta.validation.constraints.NotNull Long id) {
        accessService.requireRead(id);
        return success(deviationService.get(id));
    }
}
