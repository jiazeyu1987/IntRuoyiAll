package cn.iocoder.yudao.module.mes.controller.admin.md.item;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.kingdee.MesKingdeeBomListPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.kingdee.MesKingdeeBomListParentRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.kingdee.MesKingdeeBomListRespVO;
import cn.iocoder.yudao.module.mes.service.md.item.kingdee.MesKingdeeBomListService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestParam;
import jakarta.validation.constraints.Positive;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.kingdee.MesKingdeeBomListUpdateReqVO;
import cn.iocoder.yudao.module.mes.service.md.item.kingdee.MesKingdeeBomListEditService;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.kingdee.MesKingdeeBomListCreateReqVO;
import cn.iocoder.yudao.module.mes.service.md.item.kingdee.MesKingdeeBomListCreateService;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - ERP 物料清单")
@RestController
@RequestMapping("/erp/bom-list")
@Validated
public class MesKingdeeBomListController {

    @Resource
    private MesKingdeeBomListService bomListService;

    @Resource
    private MesKingdeeBomListCreateService createService;

    @Resource
    private MesKingdeeBomListEditService editService;

    @DeleteMapping("/delete")
    @Operation(summary = "删除选中的物料清单子项")
    @PreAuthorize("@ss.hasPermission('erp:data-bom:operate')")
    public CommonResult<Boolean> delete(@RequestParam("id") @Positive Long id) {
        editService.delete(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "读取待修改物料清单行")
    @PreAuthorize("@ss.hasPermission('erp:data-bom:operate')")
    public CommonResult<MesKingdeeBomListRespVO> get(@RequestParam("id") @Positive Long id) {
        return success(editService.get(id));
    }

    @PutMapping("/update")
    @Operation(summary = "修改物料清单行并记录历史")
    @PreAuthorize("@ss.hasPermission('erp:data-bom:operate')")
    public CommonResult<Boolean> update(@Valid @RequestBody MesKingdeeBomListUpdateReqVO request) {
        editService.update(request);
        return success(true);
    }

    @PostMapping("/create")
    @Operation(summary = "新建本地物料清单")
    @PreAuthorize("@ss.hasPermission('erp:data-bom:operate')")
    public CommonResult<Long> create(@Valid @RequestBody MesKingdeeBomListCreateReqVO request) {
        return success(createService.create(request));
    }

    @GetMapping("/page")
    @Operation(summary = "按父项物料编码分页查询 ERP 物料清单")
    @PreAuthorize("@ss.hasPermission('erp:bom-list:query')")
    public CommonResult<PageResult<MesKingdeeBomListParentRespVO>> getPage(@Valid MesKingdeeBomListPageReqVO pageReqVO) {
        return success(bomListService.getPage(pageReqVO));
    }

    @GetMapping("/details")
    @Operation(summary = "查询指定父项下符合筛选条件的 BOM 明细")
    @PreAuthorize("@ss.hasPermission('erp:bom-list:query')")
    public CommonResult<List<MesKingdeeBomListRespVO>> getDetails(
            @RequestParam("parentCode") @NotBlank String parentCode, @Valid MesKingdeeBomListPageReqVO filters) {
        return success(bomListService.getDetails(parentCode, filters));
    }

}
