package cn.iocoder.yudao.module.erp.service.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.stock.ErpStockCreateReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.stock.ErpStockUpdateReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.stock.ErpStockPageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockRecordDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockRecordMapper;
import cn.iocoder.yudao.module.erp.service.product.ErpProductService;
import cn.iocoder.yudao.module.system.service.datasync.DataSyncEditHistoryService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.PRODUCT_NOT_EXISTS;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.STOCK_ALREADY_EXISTS;
import static cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum.INITIAL_STOCK;
import static cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum.STOCK_ADJUSTMENT;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.STOCK_COUNT_NEGATIVE;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.STOCK_COUNT_NEGATIVE2;

/**
 * ERP 产品库存 Service 实现类
 *
 * @author 瑛泰源码
 */
@Service
@Validated
public class ErpStockServiceImpl implements ErpStockService {

    /**
     * 允许库存为负数
     *
     * TODO 芋艿：后续做成 db 配置
     */
    private static final Boolean NEGATIVE_STOCK_COUNT_ENABLE = false;
    private static final ErrorCode STOCK_EDIT_NOT_EXISTS = new ErrorCode(1_030_404_003, "库存记录不存在或已删除，请刷新列表");
    private static final ErrorCode STOCK_EDIT_STALE = new ErrorCode(1_030_404_004, "库存已发生变化，请重新打开修改表单后再保存");
    private static final ErrorCode STOCK_EDIT_IDENTITY = new ErrorCode(1_030_404_005, "库存的产品或仓库与选中记录不一致，请刷新列表");
    private static final ErrorCode STOCK_EDIT_UNCHANGED = new ErrorCode(1_030_404_006, "库存数量没有变化，无需保存");

    private static final ErrorCode STOCK_DELETE_NONZERO = new ErrorCode(1_030_404_007, "库存数量不为零，请先通过修改归零并保留调整记录后再删除");

    @Resource
    private ErpProductService productService;
    @Resource
    private ErpWarehouseService warehouseService;

    @Resource
    private ErpStockMapper stockMapper;
    @Resource
    private cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductMapper productMapper;

    @Resource
    private ErpStockRecordMapper stockRecordMapper;

    @Resource
    private DataSyncEditHistoryService historyService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createStock(ErpStockCreateReqVO reqVO) {
        if (stockMapper.lockProductForStockCreate(reqVO.getProductId()) == null) {
            throw exception(PRODUCT_NOT_EXISTS);
        }
        productService.validProductList(List.of(reqVO.getProductId()));
        warehouseService.validWarehouseList(List.of(reqVO.getWarehouseId()));
        if (stockMapper.selectForCreate(reqVO.getProductId(), reqVO.getWarehouseId()) != null) {
            throw exception(STOCK_ALREADY_EXISTS);
        }
        ErpStockDO stock = new ErpStockDO().setProductId(reqVO.getProductId())
                .setWarehouseId(reqVO.getWarehouseId()).setCount(reqVO.getCount());
        if (stockMapper.insert(stock) != 1 || stock.getId() == null) {
            throw new IllegalStateException("库存初始化写入失败");
        }
        // 使用库存行作为初始化凭据，库存和流水在同一事务中提交。
        ErpStockRecordDO record = new ErpStockRecordDO().setProductId(stock.getProductId())
                .setWarehouseId(stock.getWarehouseId()).setCount(stock.getCount()).setTotalCount(stock.getCount())
                .setBizType(INITIAL_STOCK.getType()).setBizId(stock.getId()).setBizItemId(stock.getId())
                .setBizNo("INIT-" + stock.getId());
        if (stockRecordMapper.insert(record) != 1) {
            throw new IllegalStateException("库存初始化流水写入失败");
        }
        return stock.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStock(ErpStockUpdateReqVO reqVO) {
        // 查询携带租户和逻辑删除条件，行锁一直保留到库存、流水、留痕共同提交。
        ErpStockDO stock = stockMapper.selectByIdForUpdate(reqVO.getId());
        if (stock == null) {
            throw exception(STOCK_EDIT_NOT_EXISTS);
        }
        if (!Objects.equals(stock.getProductId(), reqVO.getProductId())
                || !Objects.equals(stock.getWarehouseId(), reqVO.getWarehouseId())) {
            throw exception(STOCK_EDIT_IDENTITY);
        }
        BigDecimal beforeCount = stock.getCount();
        if (beforeCount == null) {
            throw new IllegalStateException("当前库存数量缺失，不能调整");
        }
        if (beforeCount.compareTo(reqVO.getExpectedCount()) != 0) {
            throw exception(STOCK_EDIT_STALE);
        }
        if (beforeCount.compareTo(reqVO.getCount()) == 0) {
            throw exception(STOCK_EDIT_UNCHANGED);
        }
        Map<String, Object> before = Map.of("count", beforeCount.stripTrailingZeros());
        if (stockMapper.updateById(new ErpStockDO().setId(stock.getId()).setCount(reqVO.getCount())) != 1) {
            throw new IllegalStateException("库存数量更新失败");
        }
        // 写入后再次锁定读取，流水和留痕都使用数据库的真实结果。
        ErpStockDO stored = stockMapper.selectByIdForUpdate(stock.getId());
        if (stored == null || stored.getCount() == null
                || !Objects.equals(stored.getId(), stock.getId())
                || !Objects.equals(stored.getProductId(), stock.getProductId())
                || !Objects.equals(stored.getWarehouseId(), stock.getWarehouseId())) {
            throw new IllegalStateException("库存更新后重读记录失败或身份不一致");
        }
        BigDecimal actualCount = stored.getCount();
        if (actualCount.compareTo(beforeCount) == 0) {
            throw new IllegalStateException("库存更新后实际数量没有变化");
        }
        ErpStockRecordDO record = new ErpStockRecordDO().setProductId(stored.getProductId())
                .setWarehouseId(stored.getWarehouseId()).setCount(actualCount.subtract(beforeCount))
                .setTotalCount(actualCount).setBizType(STOCK_ADJUSTMENT.getType())
                .setBizId(stored.getId()).setBizItemId(stored.getId()).setBizNo("ADJUST-" + stored.getId());
        if (stockRecordMapper.insert(record) != 1) {
            throw new IllegalStateException("库存调整流水写入失败");
        }
        Map<String, Object> after = Map.of("count", actualCount.stripTrailingZeros());
        historyService.record("stock", String.valueOf(stored.getId()), before, after);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteStock(Long id) {
        // 同租户、未删除的目标行先加锁。并发数量变化提交后再校验，禁止丢失库存。
        ErpStockDO stock = stockMapper.selectByIdForUpdate(id);
        if (stock == null) {
            throw exception(STOCK_EDIT_NOT_EXISTS);
        }
        if (stock.getCount() == null) {
            throw new IllegalStateException("当前库存数量缺失，不能删除");
        }
        if (stock.getCount().compareTo(BigDecimal.ZERO) != 0) {
            throw exception(STOCK_DELETE_NONZERO);
        }
        // 仅移除零库存的有效维度，流水和历史仍保留原库存编号。
        if (stockMapper.deleteZeroStock(id) != 1) {
            throw new IllegalStateException("零库存删除失败，请刷新列表");
        }
    }

    @Override
    public ErpStockDO getStock(Long id) {
        return stockMapper.selectById(id);
    }

    @Override
    public ErpStockDO getStock(Long productId, Long warehouseId) {
        return stockMapper.selectByProductIdAndWarehouseId(productId, warehouseId);
    }

    @Override
    public BigDecimal getStockCount(Long productId) {
        BigDecimal count = stockMapper.selectSumByProductId(productId);
        return count != null ? count : BigDecimal.ZERO;
    }

    @Override
    public PageResult<ErpStockDO> getStockPage(ErpStockPageReqVO pageReqVO) {
        if (pageReqVO.getSyncCode() != null && !pageReqVO.getSyncCode().isBlank()) {
            var product = productMapper.selectByBarCode(pageReqVO.getSyncCode());
            if (product == null) { return PageResult.empty(); }
            pageReqVO.setProductId(product.getId());
        }
        return stockMapper.selectPage(pageReqVO);
    }

    @Override
    public BigDecimal updateStockCountIncrement(Long productId, Long warehouseId, BigDecimal count) {
        // 1.1 查询当前库存
        ErpStockDO stock = stockMapper.selectByProductIdAndWarehouseId(productId, warehouseId);
        if (stock == null) {
            stock = new ErpStockDO().setProductId(productId).setWarehouseId(warehouseId).setCount(BigDecimal.ZERO);
            stockMapper.insert(stock);
        }
        // 1.2 校验库存是否充足
        if (!NEGATIVE_STOCK_COUNT_ENABLE && stock.getCount().add(count).compareTo(BigDecimal.ZERO) < 0) {
            throw exception(STOCK_COUNT_NEGATIVE, productService.getProduct(productId).getName(),
                    warehouseService.getWarehouse(warehouseId).getName(), stock.getCount(), count);
        }

        // 2. 库存变更
        int updateCount = stockMapper.updateCountIncrement(stock.getId(), count, NEGATIVE_STOCK_COUNT_ENABLE);
        if (updateCount == 0) {
            // 此时不好去查询最新库存，所以直接抛出该提示，不提供具体库存数字
            throw exception(STOCK_COUNT_NEGATIVE2, productService.getProduct(productId).getName(),
                    warehouseService.getWarehouse(warehouseId).getName());
        }

        // 3. 返回最新库存
        return stock.getCount().add(count);
    }

}