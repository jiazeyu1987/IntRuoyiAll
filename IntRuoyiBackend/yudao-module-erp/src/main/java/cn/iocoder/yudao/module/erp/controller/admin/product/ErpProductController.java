package cn.iocoder.yudao.module.erp.controller.admin.product;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.product.ErpKingdeeProductSyncRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.product.ErpKingdeeProductCodeSyncReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.product.ErpProductPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.product.ErpProductRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.product.ProductSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.service.product.ErpProductService;
import cn.iocoder.yudao.module.erp.service.product.sync.ErpKingdeeProductSyncResult;
import cn.iocoder.yudao.module.erp.service.product.sync.ErpKingdeeProductSyncService;
import cn.iocoder.yudao.module.erp.service.sync.runtime.*;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTypeEnum;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTriggerTypeEnum;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.List;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

@Tag(name = "管理后台 - ERP 产品")
@RestController
@RequestMapping("/erp/product")
@Validated
public class ErpProductController {

    @Resource
    private ErpKingdeeSyncRuntimeService syncRuntimeService;

    @Resource
    private ErpProductService productService;
    @Resource
    private ErpKingdeeProductSyncService kingdeeProductSyncService;

    @Resource
    private cn.iocoder.yudao.module.erp.service.product.ErpProductImportService productImportService;

    @GetMapping("/import-template")
    @PreAuthorize("@ss.hasPermission('erp:product:create')")
    public void importTemplate(HttpServletResponse response) throws IOException {
        ExcelUtils.write(response, "物料导入模板.xls", "数据", ErpProductRespVO.class, java.util.Collections.emptyList());
    }

    @PostMapping("/import")
    @Operation(summary = "导入物料（仅新增，整批事务）")
    @PreAuthorize("@ss.hasPermission('erp:product:create')")
    public CommonResult<Integer> importProducts(@RequestParam("file") org.springframework.web.multipart.MultipartFile file) throws IOException {
        return success(productImportService.importProducts(ExcelUtils.read(file, ErpProductRespVO.class)));
    }

    @PostMapping("/create")
    @Operation(summary = "创建产品")
    @PreAuthorize("@ss.hasPermission('erp:product:create')")
    public CommonResult<Long> createProduct(@Valid @RequestBody ProductSaveReqVO createReqVO) {
        return success(productService.createProduct(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新产品")
    @PreAuthorize("@ss.hasPermission('erp:product:update')")
    public CommonResult<Boolean> updateProduct(@Valid @RequestBody ProductSaveReqVO updateReqVO) {
        productService.updateProduct(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除产品")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('erp:product:delete')")
    public CommonResult<Boolean> deleteProduct(@RequestParam("id") Long id) {
        productService.deleteProduct(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得产品")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('erp:product:query')")
    public CommonResult<ErpProductRespVO> getProduct(@RequestParam("id") Long id) {
        ErpProductDO product = productService.getProduct(id);
        return success(BeanUtils.toBean(product, ErpProductRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得产品分页")
    @PreAuthorize("@ss.hasPermission('erp:product:query')")
    public CommonResult<PageResult<ErpProductRespVO>> getProductPage(@Valid ErpProductPageReqVO pageReqVO) {
        return success(productService.getProductVOPage(pageReqVO));
    }

    @GetMapping("/simple-page")
    @Operation(summary = "分页搜索启用产品下拉选项")
    public CommonResult<PageResult<ErpProductRespVO>> getProductSimplePage(@Valid ErpProductPageReqVO reqVO) {
        if (PageParam.PAGE_SIZE_NONE.equals(reqVO.getPageSize())) {
            throw new IllegalArgumentException("产品选项必须分页查询");
        }
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        PageResult<ErpProductRespVO> page = productService.getProductVOPage(reqVO);
        return success(new PageResult<>(convertList(page.getList(), ErpProductController::simpleProduct), page.getTotal()));
    }

    @GetMapping("/simple-by-ids")
    @Operation(summary = "按编号回显已选产品")
    public CommonResult<List<ErpProductRespVO>> getProductSimpleByIds(
            @RequestParam("ids") @jakarta.validation.constraints.Size(min = 1, max = 100) List<Long> ids) {
        // Existing documents may reference a product disabled after the document was saved.
        // ID hydration preserves that saved reference; the search page still selects enabled products only.
        List<ErpProductRespVO> products = productService.getProductVOList(ids);
        if (products.size() != ids.stream().distinct().count()) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("已选产品不存在或已删除");
        }
        return success(convertList(products, ErpProductController::simpleProduct));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "获得产品精简列表", description = "只包含被开启的产品，主要用于前端的下拉选项")
    public CommonResult<List<ErpProductRespVO>> getProductSimpleList() {
        List<ErpProductRespVO> list = productService.getProductVOListByStatus(CommonStatusEnum.ENABLE.getStatus());
        return success(convertList(list, ErpProductController::simpleProduct));
    }

    private static ErpProductRespVO simpleProduct(ErpProductRespVO product) {
        return new ErpProductRespVO().setId(product.getId()).setName(product.getName()).setBarCode(product.getBarCode())
                .setCategoryId(product.getCategoryId()).setCategoryName(product.getCategoryName())
                .setUnitId(product.getUnitId()).setUnitName(product.getUnitName())
                .setPurchasePrice(product.getPurchasePrice()).setSalePrice(product.getSalePrice()).setMinPrice(product.getMinPrice());
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出产品 Excel")
    @PreAuthorize("@ss.hasPermission('erp:product:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportProductExcel(@Valid ErpProductPageReqVO pageReqVO,
                                   HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        PageResult<ErpProductRespVO> pageResult = productService.getProductVOPage(pageReqVO);
        ExcelUtils.write(response, "产品.xls", "数据", ErpProductRespVO.class, pageResult.getList());
    }

    @PostMapping("/sync-kingdee")
    @Operation(summary = "同步金蝶产品")
    @PreAuthorize("@ss.hasPermission('erp:product:create')")
    public CommonResult<ErpKingdeeProductSyncRespVO> syncKingdeeProducts() {
        java.util.concurrent.atomic.AtomicReference<ErpKingdeeProductSyncResult> imported = new java.util.concurrent.atomic.AtomicReference<>();
        syncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder().pageTransactions(true)
                .syncType(ErpKingdeeSyncTypeEnum.PRODUCT)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.MANUAL)
                .windowEnd(java.time.LocalDateTime.now()).build(), context -> {
            ErpKingdeeProductSyncResult value = kingdeeProductSyncService.syncProducts();
            imported.set(value);
            // This legacy entry does not prove completion of the runtime's time window.
            return ErpKingdeeSyncRunResult.success(null,
                    value.getCreatedCount(), value.getUpdatedCount(), value.getSkippedCount(), 0);
        });
        ErpKingdeeProductSyncResult result = imported.get();
        return success(buildKingdeeProductSyncRespVO(result));
    }

    @PostMapping("/sync-kingdee-by-codes")
    @Operation(summary = "按编码同步金蝶产品")
    @PreAuthorize("@ss.hasPermission('erp:product:create')")
    public CommonResult<ErpKingdeeProductSyncRespVO> syncKingdeeProductsByCodes(
            @Valid @RequestBody ErpKingdeeProductCodeSyncReqVO reqVO) {
        java.util.concurrent.atomic.AtomicReference<ErpKingdeeProductSyncResult> imported = new java.util.concurrent.atomic.AtomicReference<>();
        syncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder().pageTransactions(true)
                .syncType(ErpKingdeeSyncTypeEnum.PRODUCT)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.MANUAL)
                .windowEnd(java.time.LocalDateTime.now()).build(), context -> {
            ErpKingdeeProductSyncResult value = kingdeeProductSyncService.syncProductsByNumbers(reqVO.getProductCodes());
            imported.set(value);
            // This legacy entry does not prove completion of the runtime's time window.
            return ErpKingdeeSyncRunResult.success(null,
                    value.getCreatedCount(), value.getUpdatedCount(), value.getSkippedCount(), 0);
        });
        ErpKingdeeProductSyncResult result = imported.get();
        return success(buildKingdeeProductSyncRespVO(result));
    }

    private ErpKingdeeProductSyncRespVO buildKingdeeProductSyncRespVO(ErpKingdeeProductSyncResult result) {
        ErpKingdeeProductSyncRespVO respVO = new ErpKingdeeProductSyncRespVO();
        respVO.setCreatedCount(result.getCreatedCount());
        respVO.setUpdatedCount(result.getUpdatedCount());
        respVO.setSkippedCount(result.getSkippedCount());
        respVO.setCreatedProductCodes(result.getCreatedProductCodes());
        respVO.setUpdatedProductCodes(result.getUpdatedProductCodes());
        respVO.setSkippedProductCodes(result.getSkippedProductCodes());
        return respVO;
    }

}
