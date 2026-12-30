package cn.iocoder.yudao.module.erp.controller.admin.stock;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.kingdee.ErpKingdeeInventoryListPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.kingdee.ErpKingdeeInventoryListRespVO;
import cn.iocoder.yudao.module.erp.service.stock.kingdee.ErpKingdeeInventoryListService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.kingdee.ErpKingdeeInventoryListUpdateReqVO;
import org.springframework.web.bind.annotation.RequestBody;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.kingdee.ErpKingdeeInventoryListCreateReqVO;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - ERP 即时库存")
@RestController
@RequestMapping("/erp/inventory-list")
@Validated
public class ErpKingdeeInventoryListController {

    @Resource
    private ErpKingdeeInventoryListService inventoryListService;

    @PostMapping("/create")
    @Operation(summary = "新建手工即时库存")
    @PreAuthorize("@ss.hasPermission('erp:data-inventory:operate')")
    public CommonResult<Long> create(@Valid @RequestBody ErpKingdeeInventoryListCreateReqVO reqVO) {
        return success(inventoryListService.create(reqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "读取即时库存修改表单")
    @PreAuthorize("@ss.hasPermission('erp:data-inventory:operate')")
    public CommonResult<ErpKingdeeInventoryListRespVO> get(@RequestParam("id") Long id) {
        return success(inventoryListService.get(id));
    }

    @PutMapping("/update")
    @Operation(summary = "修改即时库存并记录变更")
    @PreAuthorize("@ss.hasPermission('erp:data-inventory:operate')")
    public CommonResult<Boolean> update(@Valid @RequestBody ErpKingdeeInventoryListUpdateReqVO reqVO) {
        inventoryListService.update(reqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除选中的即时库存并保留修改记录")
    @PreAuthorize("@ss.hasPermission('erp:data-inventory:operate')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        inventoryListService.delete(id);
        return success(true);
    }

    @GetMapping("/page")
    @Operation(summary = "分页查询 ERP 即时库存")
    @PreAuthorize("@ss.hasPermission('erp:inventory-list:query')")
    public CommonResult<PageResult<ErpKingdeeInventoryListRespVO>> getPage(
            @Valid ErpKingdeeInventoryListPageReqVO pageReqVO) {
        return success(inventoryListService.getPage(pageReqVO));
    }

}
