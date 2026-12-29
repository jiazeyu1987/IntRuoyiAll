package cn.iocoder.yudao.module.erp.controller.admin.production;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionReplenishmentListPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionMaterialDocumentCreateReqVO;
import cn.iocoder.yudao.module.erp.service.production.ErpProductionReplenishmentListCreateService;
import cn.iocoder.yudao.module.erp.service.production.ErpProductionReplenishmentListEditService;
import cn.iocoder.yudao.module.erp.service.production.ErpProductionReplenishmentListDeleteService;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionMaterialDocumentUpdateReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionReplenishmentListRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionReplenishmentListSyncRespVO;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTriggerTypeEnum;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTypeEnum;
import cn.iocoder.yudao.module.erp.service.production.kingdee.ErpKingdeeProductionReplenishmentListService;
import cn.iocoder.yudao.module.erp.service.production.sync.ErpKingdeeProductionReplenishmentListSyncResult;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCommand;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRuntimeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicReference;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - ERP 生产补料单列表")
@RestController
@RequestMapping("/erp/production-replenishment-list")
@Validated
public class ErpProductionReplenishmentListController {

    @Resource
    private ErpKingdeeProductionReplenishmentListService productionReplenishmentListService;
    @Resource
    private ErpKingdeeSyncRuntimeService kingdeeSyncRuntimeService;

    @Resource
    private ErpProductionReplenishmentListCreateService productionReplenishmentListCreateService;

    @PostMapping("/create")
    @Operation(summary = "新建本地生产补料单")
    @PreAuthorize("@ss.hasPermission('erp:data-replenishment:operate')")
    public CommonResult<Long> create(@Valid @RequestBody ErpProductionMaterialDocumentCreateReqVO reqVO) {
        return success(productionReplenishmentListCreateService.create(reqVO));
    }

    @Resource
    private ErpProductionReplenishmentListEditService productionReplenishmentListEditService;

    @GetMapping("/get")
    @Operation(summary = "读取生产补料单编辑详情")
    @PreAuthorize("@ss.hasPermission('erp:data-replenishment:operate')")
    public CommonResult<ErpProductionReplenishmentListRespVO> get(@RequestParam("id") Long id) {
        return success(productionReplenishmentListEditService.get(id));
    }

    @PutMapping("/update")
    @Operation(summary = "修改生产补料单并记录修改历史")
    @PreAuthorize("@ss.hasPermission('erp:data-replenishment:operate')")
    public CommonResult<Boolean> update(@Valid @RequestBody ErpProductionMaterialDocumentUpdateReqVO reqVO) {
        productionReplenishmentListEditService.update(reqVO);
        return success(true);
    }

    @Resource
    private ErpProductionReplenishmentListDeleteService productionReplenishmentListDeleteService;

    @DeleteMapping("/delete")
    @Operation(summary = "删除生产补料单及明细，保留修改历史")
    @PreAuthorize("@ss.hasPermission('erp:data-replenishment:operate')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        productionReplenishmentListDeleteService.delete(id);
        return success(true);
    }

    @GetMapping("/page")
    @Operation(summary = "分页查询 ERP 生产补料单列表")
    @PreAuthorize("@ss.hasPermission('erp:production-replenishment-list:query')")
    public CommonResult<PageResult<ErpProductionReplenishmentListRespVO>> getPage(
            @Valid ErpProductionReplenishmentListPageReqVO pageReqVO) {
        return success(productionReplenishmentListService.getPage(pageReqVO));
    }

    @PostMapping("/sync-kingdee")
    @Operation(summary = "同步半年内 ERP 生产补料单")
    @PreAuthorize("@ss.hasPermission('erp:data-replenishment:operate')")
    public CommonResult<ErpProductionReplenishmentListSyncRespVO> syncKingdeeProductionReplenishmentLists() {
        LocalDateTime windowEnd = LocalDateTime.now();
        AtomicReference<ErpKingdeeProductionReplenishmentListSyncResult> resultReference =
                new AtomicReference<>();
        kingdeeSyncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder().pageTransactions(true)
                .syncType(ErpKingdeeSyncTypeEnum.PRODUCTION_REPLENISHMENT_LIST)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.MANUAL)
                .forceInitialWindowStart(true)
                .initialWindowStart(windowEnd.toLocalDate().minusMonths(6).atStartOfDay())
                .windowEnd(windowEnd)
                .build(), context -> {
            ErpKingdeeProductionReplenishmentListSyncResult result = productionReplenishmentListService.syncModifiedBetween(
                    context.getWindowStart(), context.getWindowEnd());
            resultReference.set(result);
            return ErpKingdeeSyncRunResult.success(context.getWindowEnd(),
                    result.getCreatedCount(), result.getUpdatedCount(), 0, 0);
        });
        return success(BeanUtils.toBean(resultReference.get(),
                ErpProductionReplenishmentListSyncRespVO.class));
    }

}
