package cn.iocoder.yudao.module.erp.controller.admin.production;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionPickListPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionPickListRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionPickListSyncRespVO;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTriggerTypeEnum;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTypeEnum;
import cn.iocoder.yudao.module.erp.service.production.kingdee.ErpKingdeeProductionPickListService;
import cn.iocoder.yudao.module.erp.service.production.sync.ErpKingdeeProductionPickListSyncResult;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import cn.iocoder.yudao.module.erp.service.production.kingdee.ErpProductionPickListDeleteService;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionMaterialDocumentUpdateReqVO;
import cn.iocoder.yudao.module.erp.service.production.kingdee.ErpProductionPickListEditService;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionMaterialDocumentCreateReqVO;
import cn.iocoder.yudao.module.erp.service.production.kingdee.ErpProductionPickListCreateService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicReference;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - ERP 生产领料单列表")
@RestController
@RequestMapping("/erp/production-pick-list")
@Validated
public class ErpProductionPickListController {

    @Resource
    private ErpKingdeeProductionPickListService productionPickListService;
    @Resource
    private ErpKingdeeSyncRuntimeService kingdeeSyncRuntimeService;

    @Resource
    private ErpProductionPickListCreateService createService;

    @PostMapping("/create")
    @Operation(summary = "新建本地生产领料单")
    @PreAuthorize("@ss.hasPermission('erp:data-pick:operate')")
    public CommonResult<Long> create(@Valid @RequestBody ErpProductionMaterialDocumentCreateReqVO request) {
        return success(createService.create(request));
    }

    @Resource
    private ErpProductionPickListEditService editService;

    @GetMapping("/get")
    @Operation(summary = "读取生产领料单编辑详情")
    @PreAuthorize("@ss.hasPermission('erp:data-pick:operate')")
    public CommonResult<ErpProductionPickListRespVO> get(@RequestParam("id") Long id) {
        return success(editService.get(id));
    }

    @PutMapping("/update")
    @Operation(summary = "修改生产领料单并留痕")
    @PreAuthorize("@ss.hasPermission('erp:data-pick:operate')")
    public CommonResult<Boolean> update(@Valid @RequestBody ErpProductionMaterialDocumentUpdateReqVO request) {
        editService.update(request);
        return success(true);
    }

    @Resource
    private ErpProductionPickListDeleteService deleteService;

    @DeleteMapping("/delete")
    @Operation(summary = "删除生产领料单及全部明细")
    @PreAuthorize("@ss.hasPermission('erp:data-pick:operate')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        deleteService.delete(id);
        return success(true);
    }

    @GetMapping("/page")
    @Operation(summary = "分页查询 ERP 生产领料单列表")
    @PreAuthorize("@ss.hasPermission('erp:production-pick-list:query')")
    public CommonResult<PageResult<ErpProductionPickListRespVO>> getPage(
            @Valid ErpProductionPickListPageReqVO pageReqVO) {
        return success(productionPickListService.getPage(pageReqVO));
    }

    @PostMapping("/sync-kingdee")
    @Operation(summary = "同步半年内 ERP 生产领料单")
    @PreAuthorize("@ss.hasPermission('erp:data-pick:operate')")
    public CommonResult<ErpProductionPickListSyncRespVO> syncKingdeeProductionPickLists() {
        LocalDateTime windowEnd = LocalDateTime.now();
        AtomicReference<ErpKingdeeProductionPickListSyncResult> resultReference =
                new AtomicReference<>();
        kingdeeSyncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder().pageTransactions(true)
                .syncType(ErpKingdeeSyncTypeEnum.PRODUCTION_PICK_LIST)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.MANUAL)
                .forceInitialWindowStart(true)
                .initialWindowStart(windowEnd.toLocalDate().minusMonths(6).atStartOfDay())
                .windowEnd(windowEnd)
                .build(), context -> {
            ErpKingdeeProductionPickListSyncResult result = productionPickListService.syncModifiedBetween(
                    context.getWindowStart(), context.getWindowEnd());
            resultReference.set(result);
            return ErpKingdeeSyncRunResult.success(context.getWindowEnd(),
                    result.getCreatedCount(), result.getUpdatedCount(), 0, 0);
        });
        return success(BeanUtils.toBean(resultReference.get(),
                ErpProductionPickListSyncRespVO.class));
    }

}
