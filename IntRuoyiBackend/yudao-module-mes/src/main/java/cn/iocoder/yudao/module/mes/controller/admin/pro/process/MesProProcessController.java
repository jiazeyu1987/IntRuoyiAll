package cn.iocoder.yudao.module.mes.controller.admin.pro.process;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.process.vo.MesProProcessPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.process.vo.MesProProcessMachineryRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.process.vo.MesProProcessRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.process.vo.MesProProcessCreateReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.process.vo.MesProProcessSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.process.MesProProcessDO;
import cn.iocoder.yudao.module.mes.service.pro.process.MesProProcessService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import cn.iocoder.yudao.module.mes.controller.admin.pro.craft.vo.MesCraftRegroupReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.craft.MesProCraftChangeDO;
import java.io.IOException;
import java.util.List;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.object.BeanUtils.toBean;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

@Tag(name = "管理后台 - MES 生产工序")
@RestController
@RequestMapping("/mes/pro/process")
@Validated
public class MesProProcessController {

    @Resource
    private MesProProcessService processService;

    @Resource private cn.iocoder.yudao.module.mes.service.pro.craft.MesProcessRegroupService regroup;

    @GetMapping("/regroup-options")
    @PreAuthorize("@ss.hasPermission('mes:pro-process:update')")
    public CommonResult<List<MesProProcessRespVO>> regroupOptions() {
        return success(convertList(regroup.options(), p -> new MesProProcessRespVO()
                .setId(p.getId()).setCode(p.getCode()).setName(p.getName()).setStatus(p.getStatus())));
    }

    @PostMapping("/regroup-preview")
    @PreAuthorize("@ss.hasPermission('mes:pro-process:update')")
    public CommonResult<com.alibaba.fastjson.JSONObject> previewRegroup(@Valid @RequestBody MesCraftRegroupReqVO request) {
        return success(regroup.preview(request));
    }

    @PostMapping("/regroup")
    @PreAuthorize("@ss.hasPermission('mes:pro-process:update') && @ss.hasPermission('mes:pro-craft:update') && @ss.hasPermission('mes:pro-route:version-create') && @ss.hasPermission('mes:pro-route:version-update') && @ss.hasPermission('mes:pro-route:version-submit')")
    public CommonResult<MesProCraftChangeDO> regroup(@Valid @RequestBody MesCraftRegroupReqVO request) {
        return success(regroup.submit(request));
    }

    @PostMapping("/create")
    @Operation(summary = "创建生产工序")
    @PreAuthorize("@ss.hasPermission('mes:pro-process:create')")
    public CommonResult<Long> createProcess(@Valid @RequestBody MesProProcessCreateReqVO createReqVO) {
        return success(processService.createProcess(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新生产工序")
    @PreAuthorize("@ss.hasPermission('mes:pro-process:update')")
    public CommonResult<Boolean> updateProcess(@Valid @RequestBody MesProProcessSaveReqVO updateReqVO) {
        processService.updateProcess(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除生产工序")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('mes:pro-process:delete')")
    public CommonResult<Boolean> deleteProcess(@RequestParam("id") Long id) {
        processService.deleteProcess(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得生产工序")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('mes:pro-process:query')")
    public CommonResult<MesProProcessRespVO> getProcess(@RequestParam("id") Long id,
                                                        @RequestParam(value = "routeId", required = false) Long routeId) {
        return success(processService.getProcessWithCapacity(id, routeId));
    }

    @GetMapping("/page")
    @Operation(summary = "获得生产工序分页")
    @PreAuthorize("@ss.hasPermission('mes:pro-process:query')")
    public CommonResult<PageResult<MesProProcessRespVO>> getProcessPage(@Valid MesProProcessPageReqVO pageReqVO) {
        return success(processService.getProcessPageWithCapacity(pageReqVO));
    }

    @GetMapping("/machinery-list")
    @Operation(summary = "获得生产工序关联设备产能明细")
    @Parameter(name = "processId", description = "工序编号", required = true)
    @PreAuthorize("@ss.hasPermission('mes:pro-process:query')")
    public CommonResult<List<MesProProcessMachineryRespVO>> getProcessMachineryList(@RequestParam("processId") Long processId) {
        return success(processService.getProcessMachineryList(processId));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "获得生产工序精简列表", description = "只包含被开启的工序，主要用于前端的下拉选项")
    public CommonResult<List<MesProProcessRespVO>> getProcessSimpleList() {
        List<MesProProcessDO> list = processService.getProcessListByStatus(CommonStatusEnum.ENABLE.getStatus());
        return success(convertList(list, process -> new MesProProcessRespVO()
                .setId(process.getId()).setName(process.getName()).setCode(process.getCode())
                .setAttention(process.getAttention()).setRemark(process.getRemark())));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出生产工序 Excel")
    @PreAuthorize("@ss.hasPermission('mes:pro-process:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportProcessExcel(@Valid MesProProcessPageReqVO pageReqVO,
                                   HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<MesProProcessRespVO> data = toBean(processService.getProcessPage(pageReqVO).getList(), MesProProcessRespVO.class);
        ExcelUtils.write(response, "生产工序.xls", "数据", MesProProcessRespVO.class, data);
    }

}
