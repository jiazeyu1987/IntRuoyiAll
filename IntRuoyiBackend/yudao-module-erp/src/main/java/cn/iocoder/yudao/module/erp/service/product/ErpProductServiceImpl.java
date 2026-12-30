package cn.iocoder.yudao.module.erp.service.product;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.product.ErpProductPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.product.ErpProductRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.product.ProductSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductCategoryDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductUnitDO;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;
import cn.iocoder.yudao.module.system.service.datasync.DataSyncEditHistoryService;

import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.*;

/**
 * ERP 产品 Service 实现类
 *
 * @author 瑛泰源码
 */
@Service
@Validated
public class ErpProductServiceImpl implements ErpProductService {

    @Resource
    private ErpProductMapper productMapper;

    @Resource
    private ErpProductCategoryService productCategoryService;
    @Resource
    private ErpProductUnitService productUnitService;

    @Resource
    private DataSyncEditHistoryService historyService;

    @Override
    public Long createProduct(ProductSaveReqVO createReqVO) {
        String code = createReqVO.getBarCode();
        if (code == null || code.isBlank()) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("物料编号不能为空");
        }
        if (productMapper.selectByBarCode(code.trim()) != null) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("该物料编号已存在");
        }
        ErpProductDO product = BeanUtils.toBean(createReqVO, ErpProductDO.class);
        product.setBarCode(code.trim());
        product.setManualCreated(true);
        productMapper.insert(product);
        // 返回
        return product.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateProduct(ProductSaveReqVO updateReqVO) {
        if (updateReqVO.getId() == null) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("物料编号不能为空");
        }
        ErpProductDO before = productMapper.selectByIdForUpdate(updateReqVO.getId());
        if (before == null) throw exception(PRODUCT_NOT_EXISTS);
        if (productCategoryService.getProductCategory(updateReqVO.getCategoryId()) == null) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("物料分类不存在或不属于当前租户");
        }
        if (productUnitService.getProductUnit(updateReqVO.getUnitId()) == null) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("物料单位不存在或不属于当前租户");
        }
        if (!Objects.equals(updateReqVO.getStatus(), CommonStatusEnum.ENABLE.getStatus())
                && !Objects.equals(updateReqVO.getStatus(), CommonStatusEnum.DISABLE.getStatus())) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("物料状态无效");
        }
        ErpProductDO updateObj = BeanUtils.toBean(updateReqVO, ErpProductDO.class);
        if (productMapper.updateBusinessFields(updateObj) != 1) {
            throw exception(PRODUCT_NOT_EXISTS);
        }
        ErpProductDO after = productMapper.selectByIdForUpdate(updateReqVO.getId());
        if (after == null) throw exception(PRODUCT_NOT_EXISTS);
        historyService.record("product", String.valueOf(after.getId()), businessSnapshot(before), businessSnapshot(after));
    }

    private Map<String, Object> businessSnapshot(ErpProductDO product) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("name", product.getName());
        snapshot.put("barCode", product.getBarCode());
        snapshot.put("categoryId", product.getCategoryId());
        snapshot.put("unitId", product.getUnitId());
        snapshot.put("status", product.getStatus());
        snapshot.put("standard", product.getStandard());
        snapshot.put("remark", product.getRemark());
        snapshot.put("expiryDay", product.getExpiryDay());
        snapshot.put("weight", product.getWeight());
        snapshot.put("purchasePrice", product.getPurchasePrice());
        snapshot.put("salePrice", product.getSalePrice());
        snapshot.put("minPrice", product.getMinPrice());
        return snapshot;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteProduct(Long id) {
        if (id == null) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("物料编号不能为空");
        }
        if (productMapper.selectByIdForUpdate(id) == null) throw exception(PRODUCT_NOT_EXISTS);
        Long tenantId = cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId();
        if (productMapper.hasBusinessReferences(id, tenantId)) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                    "物料已被库存、库存流水或业务单据引用，不能删除");
        }
        // BaseDO 的 @TableLogic 只标记当前物料删除，不删除独立保存的修改历史。
        if (productMapper.deleteSelectedProduct(id) != 1) throw exception(PRODUCT_NOT_EXISTS);
    }

    @Override
    public List<ErpProductDO> validProductList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        List<ErpProductDO> list = productMapper.selectByIds(ids);
        Map<Long, ErpProductDO> productMap = convertMap(list, ErpProductDO::getId);
        for (Long id : ids) {
            ErpProductDO product = productMap.get(id);
            if (productMap.get(id) == null) {
                throw exception(PRODUCT_NOT_EXISTS);
            }
            if (CommonStatusEnum.isDisable(product.getStatus())) {
                throw exception(PRODUCT_NOT_ENABLE, product.getName());
            }
        }
        return list;
    }

    @Override
    public ErpProductDO getProduct(Long id) {
        return productMapper.selectById(id);
    }

    @Override
    public List<ErpProductRespVO> getProductVOListByStatus(Integer status) {
        List<ErpProductDO> list = productMapper.selectListByStatus(status);
        return buildProductVOList(list);
    }

    @Override
    public List<ErpProductRespVO> getProductVOList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        List<ErpProductDO> list = productMapper.selectByIds(ids);
        return buildProductVOList(list);
    }

    @Override
    public PageResult<ErpProductRespVO> getProductVOPage(ErpProductPageReqVO pageReqVO) {
        PageResult<ErpProductDO> pageResult = productMapper.selectPage(pageReqVO);
        return new PageResult<>(buildProductVOList(pageResult.getList()), pageResult.getTotal());
    }

    private List<ErpProductRespVO> buildProductVOList(List<ErpProductDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ErpProductCategoryDO> categoryMap = productCategoryService.getProductCategoryMap(
                convertSet(list, ErpProductDO::getCategoryId));
        Map<Long, ErpProductUnitDO> unitMap = productUnitService.getProductUnitMap(
                convertSet(list, ErpProductDO::getUnitId));
        return BeanUtils.toBean(list, ErpProductRespVO.class, product -> {
            MapUtils.findAndThen(categoryMap, product.getCategoryId(),
                    category -> product.setCategoryName(category.getName()));
            MapUtils.findAndThen(unitMap, product.getUnitId(),
                    unit -> product.setUnitName(unit.getName()));
        });
    }

    @Override
    public Long getProductCountByCategoryId(Long categoryId) {
        return productMapper.selectCountByCategoryId(categoryId);
    }

    @Override
    public Long getProductCountByUnitId(Long unitId) {
        return productMapper.selectCountByUnitId(unitId);
    }

}
