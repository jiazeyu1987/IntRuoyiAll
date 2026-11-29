package cn.iocoder.yudao.module.erp.controller.admin.sync;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.controller.admin.sync.vo.ErpKingdeeFullSyncReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.sync.vo.ErpKingdeeFullSyncRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.sync.vo.ErpKingdeeProductionOrderCreateReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.sync.vo.ErpKingdeeProductionOrderCreateRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.sync.vo.ErpKingdeeSyncRunPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.sync.vo.ErpKingdeeSyncRunRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.sync.vo.ErpKingdeeSyncWatermarkRespVO;
import cn.iocoder.yudao.module.erp.service.sync.admin.ErpKingdeeProductionOrderCreateService;
import cn.iocoder.yudao.module.erp.service.sync.admin.ErpKingdeeSyncAdminService;
import cn.iocoder.yudao.module.erp.service.sync.admin.ErpKingdeeSyncRunRecoveryService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - ERP 金蝶同步运行")
@RestController
@RequestMapping("/erp/kingdee-sync")
@Validated
public class ErpKingdeeSyncController {

    @Resource
    private ErpKingdeeSyncAdminService syncAdminService;
    @Resource
    private ErpKingdeeProductionOrderCreateService productionOrderCreateService;

    @Resource
    private ErpKingdeeSyncRunRecoveryService runRecoveryService;

    @GetMapping("/run/get")
    @Operation(summary = "刷新单条同步运行记录")
    @PreAuthorize("@ss.hasPermission('erp:kingdee-sync:query')")
    public CommonResult<ErpKingdeeSyncRunRespVO> getRun(@RequestParam Long id) {
        return success(syncAdminService.enrichResumeInfo(cn.iocoder.yudao.framework.common.util.object.BeanUtils.toBean(
                runRecoveryService.getRun(id), ErpKingdeeSyncRunRespVO.class)));
    }

    @PostMapping("/run/pause")
    @Operation(summary = "请求暂停并保留同步断点")
    @PreAuthorize("@ss.hasPermission('erp:kingdee-sync:query') and (@ss.hasPermission('erp:data-config:operate') or @ss.hasPermission(T(cn.iocoder.yudao.framework.common.enums.ErpDataPermission).forSyncType(#reqVO.syncType)))")
    public CommonResult<Boolean> pauseSync(
            @Valid @RequestBody cn.iocoder.yudao.module.erp.controller.admin.sync.vo.ErpKingdeeResumeSyncReqVO reqVO) {
        try {
            runRecoveryService.requestPause(reqVO.getRunId(), reqVO.getSyncType());
            return success(true);
        } catch (IllegalStateException failure) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                    cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_TABLE_AUTO_SYNC_EXECUTE_FAILED, failure.getMessage());
        }
    }

    @PostMapping("/run/resume")
    @Operation(summary = "从已提交断点继续全量同步")
    @PreAuthorize("@ss.hasPermission('erp:kingdee-sync:query') and (@ss.hasPermission('erp:data-config:operate') or @ss.hasPermission(T(cn.iocoder.yudao.framework.common.enums.ErpDataPermission).forSyncType(#reqVO.syncType)))")
    public CommonResult<ErpKingdeeFullSyncRespVO> resumeSync(
            @Valid @RequestBody cn.iocoder.yudao.module.erp.controller.admin.sync.vo.ErpKingdeeResumeSyncReqVO reqVO) {
        return success(syncAdminService.resumeSync(reqVO.getRunId(), reqVO.getSyncType()));
    }

    @org.springframework.web.bind.annotation.DeleteMapping("/run/delete")
    @Operation(summary = "先停止执行再删除同步运行记录")
    @PreAuthorize("@ss.hasPermission('erp:data-config:operate') and @ss.hasPermission('erp:kingdee-sync:query')")
    public CommonResult<Boolean> deleteRun(@RequestParam Long id) {
        try {
            return success(runRecoveryService.stopAndDelete(id));
        } catch (IllegalStateException failure) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                    cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_TABLE_AUTO_SYNC_EXECUTE_FAILED,
                    failure.getMessage());
        }
    }

    @PostMapping("/run/recover")
    @Operation(summary = "核验集群并结束已中断的同步记录")
    @PreAuthorize("@ss.hasPermission('erp:data-config:operate') and @ss.hasPermission('erp:kingdee-sync:query')")
    public CommonResult<Boolean> recoverRun(@RequestParam Long id) {
        try {
            runRecoveryService.recover(id);
        } catch (IllegalStateException failure) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                    cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_TABLE_AUTO_SYNC_EXECUTE_FAILED,
                    failure.getMessage());
        }
        return success(true);
    }

    @Resource
    private cn.iocoder.yudao.module.erp.dal.mysql.sync.ErpKingdeeSyncFailureMapper failureMapper;

    @GetMapping("/failure/page")
    @Operation(summary = "分页查询同步运行失败明细")
    @PreAuthorize("@ss.hasPermission('erp:kingdee-sync:query')")
    public CommonResult<PageResult<cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncFailureDO>> getFailurePage(
            @Valid cn.iocoder.yudao.module.erp.controller.admin.sync.vo.ErpKingdeeSyncFailurePageReqVO req) {
        if (runRecoveryService.getRun(req.getRunId()) == null) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                    cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_TABLE_AUTO_SYNC_EXECUTE_FAILED,
                    "当前租户不存在该同步运行记录");
        }
        return success(failureMapper.selectPage(req));
    }

    @GetMapping("/run/page")
    @Operation(summary = "分页查询 ERP 金蝶同步运行记录")
    @PreAuthorize("@ss.hasPermission('erp:kingdee-sync:query')")
    public CommonResult<PageResult<ErpKingdeeSyncRunRespVO>> getRunPage(
            @Valid ErpKingdeeSyncRunPageReqVO pageReqVO) {
        return success(syncAdminService.getRunPage(pageReqVO));
    }

    @GetMapping("/watermark/list")
    @Operation(summary = "查询 ERP 金蝶同步水位")
    @PreAuthorize("@ss.hasPermission('erp:kingdee-sync:query')")
    public CommonResult<List<ErpKingdeeSyncWatermarkRespVO>> getWatermarkList() {
        return success(syncAdminService.getWatermarks());
    }

    @PostMapping("/incremental-sync")
    @Operation(summary = "增量同步 ERP 金蝶表格")
    @PreAuthorize("@ss.hasPermission('erp:data-config:operate') or (@ss.hasPermission(T(cn.iocoder.yudao.framework.common.enums.ErpDataPermission).forSyncType(#reqVO.syncType)) and (#reqVO.syncType != 'STOCK' or @ss.hasPermission('erp:data-inventory:operate')))")
    public CommonResult<ErpKingdeeFullSyncRespVO> runIncrementalSync(
            @Valid @RequestBody ErpKingdeeFullSyncReqVO reqVO) {
        return success(syncAdminService.runIncrementalSync(reqVO.getSyncType()));
    }

    @PostMapping("/full-sync")
    @Operation(summary = "全量同步 ERP 金蝶表格")
    @PreAuthorize("@ss.hasPermission('erp:data-config:operate') or (@ss.hasPermission(T(cn.iocoder.yudao.framework.common.enums.ErpDataPermission).forSyncType(#reqVO.syncType)) and (#reqVO.syncType != 'STOCK' or @ss.hasPermission('erp:data-inventory:operate')))")
    public CommonResult<ErpKingdeeFullSyncRespVO> runFullSync(
            @Valid @RequestBody ErpKingdeeFullSyncReqVO reqVO) {
        return success(syncAdminService.runFullSync(reqVO.getSyncType()));
    }

    @PostMapping("/full-sync-recent")
    @Operation(summary = "后台全量同步最近指定天数内的数据，跳过已有记录")
    @PreAuthorize("@ss.hasPermission('erp:data-config:operate') or (@ss.hasPermission(T(cn.iocoder.yudao.framework.common.enums.ErpDataPermission).forSyncType(#reqVO.syncType)) and (#reqVO.syncType != 'STOCK' or @ss.hasPermission('erp:data-inventory:operate')))")
    public CommonResult<ErpKingdeeFullSyncRespVO> runRecentFullSync(
            @Valid @RequestBody cn.iocoder.yudao.module.erp.controller.admin.sync.vo.ErpKingdeeRecentFullSyncReqVO reqVO) {
        return success(syncAdminService.runRecentFullSync(reqVO.getSyncType(), reqVO.getDays(), reqVO.getClickedAt()));
    }

    @PostMapping("/production-order/create")
    @Operation(summary = "创建并提交 ERP 金蝶生产工单")
    @PreAuthorize("@ss.hasPermission('erp:data-order:operate')")
    public CommonResult<ErpKingdeeProductionOrderCreateRespVO> createProductionOrder(
            @Valid @RequestBody ErpKingdeeProductionOrderCreateReqVO reqVO) {
        return success(productionOrderCreateService.createProductionOrder(reqVO));
    }
}
