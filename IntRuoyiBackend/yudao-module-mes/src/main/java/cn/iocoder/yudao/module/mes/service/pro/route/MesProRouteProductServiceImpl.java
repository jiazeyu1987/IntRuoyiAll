package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesWorkOrderRoutePin;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.product.MesProRouteProductCopyReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.product.MesProRouteProductSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProductBomDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProductDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProductBomMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProductMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProductMigrationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.*;

/**
 * MES 工艺路线产品 Service 实现类
 *
 * @author 瑛泰源码
 */
@Service
@Validated
public class MesProRouteProductServiceImpl implements MesProRouteProductService {
    @Resource
    private cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService itemService;

    private static final String PRODUCTS_CONFIG_KEY = "products";
    private static final Set<String> READABLE_ROUTE_VERSION_STATUSES = Set.of(
            MesProRouteVersionLifecycleServiceImpl.STATUS_DRAFT,
            MesProRouteVersionLifecycleServiceImpl.STATUS_PENDING_APPROVAL,
            MesProRouteVersionLifecycleServiceImpl.STATUS_READY_TO_PUBLISH,
            MesProRouteVersionLifecycleServiceImpl.STATUS_ACTIVE,
            MesProRouteVersionLifecycleServiceImpl.STATUS_SUPERSEDED,
            MesProRouteVersionLifecycleServiceImpl.STATUS_REJECTED,
            MesProRouteVersionLifecycleServiceImpl.STATUS_CANCELLED);

    @Resource
    private MesProRouteProductMapper routeProductMapper;
    @Resource
    private MesProRouteProductMigrationMapper migrationMapper;
    @Resource
    private MesProRouteProductBomMapper routeProductBomMapper;
    @Resource
    private MesProRouteVersionMapper routeVersionMapper;
    @Resource
    private MesProRouteMapper routeMapper;

    @Resource
    @Lazy
    private MesProRouteService routeService;
    @Resource
    @Lazy
    private MesProRouteProductBomService routeProductBomService;
    @Resource
    private MesProRouteCandidateConfigService routeCandidateConfigService;

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public CandidateProductSaveReceipt saveCandidateRouteProduct(MesProRouteProductSaveReqVO reqVO,
                                                                 String expectedRouteSnapshotSha256) {
        return saveCandidateProductWithReceipt(reqVO.getRouteId(), reqVO.getRouteVersionId(),
                expectedRouteSnapshotSha256, () -> createRouteProduct(reqVO));
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public CandidateProductSaveReceipt copyCandidateRouteProductWithReceipt(Long routeId, Long routeVersionId,
            Long sourceItemId, Long targetItemId, String expectedRouteSnapshotSha256) {
        return saveCandidateProductWithReceipt(routeId, routeVersionId, expectedRouteSnapshotSha256,
                () -> copyCandidateRouteProduct(routeId, routeVersionId, sourceItemId, targetItemId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public CandidateProductSaveReceipt unbindRouteProductWithReceipt(Long routeId, Long itemId, Long routeVersionId,
                                                                    String expectedRouteSnapshotSha256) {
        return saveCandidateProductWithReceipt(routeId, routeVersionId, expectedRouteSnapshotSha256,
                () -> unbindRouteProduct(routeId, itemId));
    }

    private CandidateProductSaveReceipt saveCandidateProductWithReceipt(Long routeId, Long routeVersionId,
            String expectedRouteSnapshotSha256, Runnable save) {
        if (routeVersionId == null || StrUtil.isBlank(expectedRouteSnapshotSha256)) {
            throw exception(PRO_ROUTE_CANDIDATE_FINGERPRINT_REQUIRED, routeVersionId);
        }
        // 与候选快照写入共用目录锁。校验、产品变更和回执读取之间不能插入他人保存。
        craftService.lockCatalog();
        MesProRouteVersionDO before = requireDraftCandidateVersion(routeVersionId, routeId);
        if (!Objects.equals(expectedRouteSnapshotSha256, before.getRouteSnapshotSha256())) {
            throw exception(PRO_ROUTE_CANDIDATE_CONTENT_CONFLICT, routeVersionId);
        }
        save.run();
        MesProRouteVersionDO after = requireDraftCandidateVersion(routeVersionId, routeId);
        return new CandidateProductSaveReceipt(routeVersionId, expectedRouteSnapshotSha256,
                after.getRouteSnapshotSha256());
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Long createRouteProduct(MesProRouteProductSaveReqVO createReqVO) {
        MesProRouteVersionDO candidateVersion = requireDraftCandidateVersion(
                createReqVO.getRouteVersionId(), createReqVO.getRouteId());
        if (candidateVersion != null) {
            itemService.validateItemExistsAndEnable(createReqVO.getItemId());
            checkOtherRouteBinding(createReqVO.getRouteId(), createReqVO.getItemId());
            routeCandidateConfigService.saveConfigSnapshot(candidateVersion.getId(), PRODUCTS_CONFIG_KEY,
                    buildRouteProductsSnapshotWith(candidateVersion, createReqVO.getRouteId(), buildProductSnapshot(createReqVO)));
            return candidateVersion.getId();
        }
        // 1.0 已启用的工艺路线，不允许操作
        routeService.validateRouteNotEnable(createReqVO.getRouteId());
        // 1.1 校验产品唯一性（一个产品只能关联一条工艺路线）
        checkOtherRouteBinding(createReqVO.getRouteId(), createReqVO.getItemId());
        validateItemUnique(null, createReqVO.getItemId());

        // 2. 插入
        MesProRouteProductDO routeProduct = BeanUtils.toBean(createReqVO, MesProRouteProductDO.class);
        routeProductMapper.insert(routeProduct);
        return routeProduct.getId();
    }

    private MesProRouteVersionDO requireDraftCandidateVersion(Long routeVersionId, Long routeId) {
        if (routeVersionId == null) {
            return null;
        }
        MesProRouteVersionDO routeVersion = routeVersionMapper.selectById(routeVersionId);
        if (routeVersion == null) {
            throw exception(PRO_ROUTE_VERSION_NOT_EXISTS, routeVersionId);
        }
        if (Objects.equals(routeVersion.getRouteId(), routeId)
                && Boolean.FALSE.equals(routeVersion.getActive())
                && MesProRouteVersionLifecycleServiceImpl.STATUS_DRAFT.equals(routeVersion.getLifecycleStatus())) {
            return routeVersion;
        }
        throw exception(PRO_ROUTE_VERSION_CANDIDATE_NOT_PUBLISHABLE,
                routeVersion.getId(), routeVersion.getLifecycleStatus());
    }

    private Map<String, Object> buildProductSnapshot(MesProRouteProductSaveReqVO reqVO) {
        Map<String, Object> product = new LinkedHashMap<>();
        product.put("routeId", reqVO.getRouteId());
        product.put("itemId", reqVO.getItemId());
        product.put("quantity", reqVO.getQuantity());
        product.put("productionTime", reqVO.getProductionTime());
        product.put("timeUnitType", reqVO.getTimeUnitType());
        product.put("remark", reqVO.getRemark());
        return product;
    }

    private Map<String, Object> buildProductSnapshot(MesProRouteProductDO productDO) {
        Map<String, Object> product = new LinkedHashMap<>();
        product.put("routeId", productDO.getRouteId());
        product.put("itemId", productDO.getItemId());
        product.put("quantity", productDO.getQuantity());
        product.put("productionTime", productDO.getProductionTime());
        product.put("timeUnitType", productDO.getTimeUnitType());
        product.put("remark", productDO.getRemark());
        return product;
    }

    private Map<String, Object> buildRouteProductsSnapshotWith(MesProRouteVersionDO candidateVersion, Long routeId,
                                                               Map<String, Object> product) {
        Map<String, Object> products = resolveRouteProductsSnapshot(candidateVersion, routeId);
        products.put(String.valueOf(product.get("itemId")), product);
        return products;
    }

    private Map<String, Object> resolveRouteProductsSnapshot(MesProRouteVersionDO candidateVersion, Long routeId) {
        Map<String, Object> products = new LinkedHashMap<>();
        Object snapshot = resolveConfigSnapshot(candidateVersion, PRODUCTS_CONFIG_KEY);
        boolean hasProductSnapshot = snapshot != null;
        boolean hasLegacyProductNameSnapshot = false;
        if (snapshot instanceof JSONObject productsByKey) {
            for (Map.Entry<String, Object> entry : productsByKey.entrySet()) {
                hasLegacyProductNameSnapshot |= collectProductSnapshot(
                        products, entry.getValue(), candidateVersion.getId());
            }
        } else if (snapshot instanceof JSONArray productList) {
            for (Object value : productList) {
                hasLegacyProductNameSnapshot |= collectProductSnapshot(
                        products, value, candidateVersion.getId());
            }
        } else if (snapshot != null) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, candidateVersion.getId());
        }
        if (hasLegacyProductNameSnapshot) {
            mergeFormalRouteProducts(products, routeId, candidateVersion.getId());
        }
        if (hasProductSnapshot) {
            return products;
        }
        for (MesProRouteProductDO product : routeProductMapper.selectListByRouteId(routeId)) {
            products.put(String.valueOf(product.getItemId()), buildProductSnapshot(product));
        }
        return products;
    }

    private boolean collectProductSnapshot(Map<String, Object> products, Object value, Long candidateRouteVersionId) {
        if (value instanceof JSONObject || value instanceof Map<?, ?>) {
            Map<String, Object> product = normalizeProductSnapshot(value, candidateRouteVersionId);
            Object itemId = product.get("itemId");
            if (itemId == null) {
                throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, candidateRouteVersionId);
            }
            products.put(String.valueOf(itemId), product);
            return false;
        }
        if (value instanceof String productName && StrUtil.isNotBlank(productName)) {
            return true;
        }
        throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, candidateRouteVersionId);
    }

    private void mergeFormalRouteProducts(Map<String, Object> products, Long routeId, Long candidateRouteVersionId) {
        List<MesProRouteProductDO> formalProducts = routeProductMapper.selectListByRouteId(routeId);
        if (formalProducts == null || formalProducts.isEmpty()) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, candidateRouteVersionId);
        }
        for (MesProRouteProductDO formalProduct : formalProducts) {
            if (formalProduct.getItemId() == null) {
                throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, candidateRouteVersionId);
            }
            products.putIfAbsent(String.valueOf(formalProduct.getItemId()), buildProductSnapshot(formalProduct));
        }
    }

    private Object resolveConfigSnapshot(MesProRouteVersionDO candidateVersion, String configKey) {
        if (candidateVersion == null || StrUtil.isBlank(candidateVersion.getRouteSnapshotJson())) {
            return null;
        }
        JSONObject snapshot = JSON.parseObject(candidateVersion.getRouteSnapshotJson());
        JSONObject configSnapshots = snapshot == null ? null : snapshot.getJSONObject("configSnapshots");
        return configSnapshots == null ? null : configSnapshots.get(configKey);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> normalizeProductSnapshot(Object value, Long candidateRouteVersionId) {
        if (value instanceof JSONObject product) {
            return new LinkedHashMap<>(product);
        }
        if (value instanceof Map<?, ?> product) {
            Map<String, Object> normalized = new LinkedHashMap<>();
            product.forEach((key, productValue) -> normalized.put(String.valueOf(key), productValue));
            return normalized;
        }
        throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, candidateRouteVersionId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Long copyRouteProduct(MesProRouteProductCopyReqVO copyReqVO) {
        MesProRouteProductDO sourceProduct = routeProductMapper.selectById(copyReqVO.getSourceRouteProductId());
        validateRouteProductExists(sourceProduct);
        MesProRouteVersionDO candidateVersion = requireDraftCandidateVersion(
                copyReqVO.getRouteVersionId(), sourceProduct.getRouteId());
        if (candidateVersion != null) {
            itemService.validateItemExistsAndEnable(copyReqVO.getTargetItemId());
            checkOtherRouteBinding(sourceProduct.getRouteId(), copyReqVO.getTargetItemId());
            MesProRouteProductDO targetProduct = buildCopiedProduct(sourceProduct, copyReqVO);
            routeCandidateConfigService.saveConfigSnapshot(candidateVersion.getId(), "products",
                    buildRouteProductsSnapshotWith(candidateVersion, sourceProduct.getRouteId(), buildProductSnapshot(targetProduct)));
            routeCandidateConfigService.saveConfigSnapshot(candidateVersion.getId(), "productBoms",
                    buildRouteProductBomsSnapshotForProductCopy(candidateVersion, sourceProduct.getRouteId(),
                            sourceProduct.getItemId(), copyReqVO.getTargetItemId()));
            return candidateVersion.getId();
        }
        routeService.validateRouteNotEnable(sourceProduct.getRouteId());
        checkOtherRouteBinding(sourceProduct.getRouteId(), copyReqVO.getTargetItemId());
        validateItemUnique(null, copyReqVO.getTargetItemId());

        MesProRouteProductDO targetProduct = buildCopiedProduct(sourceProduct, copyReqVO);
        routeProductMapper.insert(targetProduct);

        for (MesProRouteProductBomDO sourceBom : routeProductBomMapper.selectListByRouteIdAndProductId(
                sourceProduct.getRouteId(), sourceProduct.getItemId())) {
            MesProRouteProductBomDO targetBom = BeanUtils.toBean(sourceBom, MesProRouteProductBomDO.class);
            targetBom.setId(null);
            targetBom.setRouteId(sourceProduct.getRouteId());
            targetBom.setProductId(copyReqVO.getTargetItemId());
            routeProductBomMapper.insert(targetBom);
        }
        return targetProduct.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Long copyCandidateRouteProduct(Long routeId, Long routeVersionId, Long sourceItemId, Long targetItemId) {
        MesProRouteVersionDO candidateVersion = requireDraftCandidateVersion(routeVersionId, routeId);
        itemService.validateItemExistsAndEnable(targetItemId);
        checkOtherRouteBinding(routeId, targetItemId);
        Map<String, Object> products = resolveRouteProductsSnapshot(candidateVersion, routeId);
        Object sourceSnapshot = products.get(String.valueOf(sourceItemId));
        if (sourceSnapshot == null) {
            throw exception(PRO_ROUTE_PRODUCT_NOT_EXISTS);
        }
        Map<String, Object> sourceProduct = normalizeProductSnapshot(sourceSnapshot, candidateVersion.getId());
        Map<String, Object> targetProduct = new LinkedHashMap<>(sourceProduct);
        targetProduct.put("routeId", routeId);
        targetProduct.put("itemId", targetItemId);
        products.put(String.valueOf(targetItemId), targetProduct);
        routeCandidateConfigService.saveConfigSnapshot(candidateVersion.getId(), PRODUCTS_CONFIG_KEY, products);
        routeCandidateConfigService.saveConfigSnapshot(candidateVersion.getId(), "productBoms",
                buildRouteProductBomsSnapshotForProductCopy(
                        candidateVersion, routeId, sourceItemId, targetItemId));
        return candidateVersion.getId();
    }

    private MesProRouteProductDO buildCopiedProduct(MesProRouteProductDO sourceProduct,
                                                    MesProRouteProductCopyReqVO copyReqVO) {
        MesProRouteProductDO targetProduct = BeanUtils.toBean(sourceProduct, MesProRouteProductDO.class);
        targetProduct.setId(null);
        targetProduct.setRouteId(sourceProduct.getRouteId());
        targetProduct.setItemId(copyReqVO.getTargetItemId());
        targetProduct.setQuantity(copyReqVO.getQuantity() != null ? copyReqVO.getQuantity() : sourceProduct.getQuantity());
        targetProduct.setProductionTime(copyReqVO.getProductionTime() != null
                ? copyReqVO.getProductionTime() : sourceProduct.getProductionTime());
        targetProduct.setTimeUnitType(copyReqVO.getTimeUnitType() != null
                ? copyReqVO.getTimeUnitType() : sourceProduct.getTimeUnitType());
        targetProduct.setRemark(copyReqVO.getRemark() != null ? copyReqVO.getRemark() : sourceProduct.getRemark());
        return targetProduct;
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void updateRouteProduct(MesProRouteProductSaveReqVO updateReqVO) {
        MesProRouteVersionDO candidateVersion = requireDraftCandidateVersion(
                updateReqVO.getRouteVersionId(), updateReqVO.getRouteId());
        if (candidateVersion != null) {
            itemService.validateItemExistsAndEnable(updateReqVO.getItemId());
            checkOtherRouteBinding(updateReqVO.getRouteId(), updateReqVO.getItemId());
            routeCandidateConfigService.saveConfigSnapshot(candidateVersion.getId(), PRODUCTS_CONFIG_KEY,
                    buildRouteProductsSnapshotWith(candidateVersion, updateReqVO.getRouteId(), buildProductSnapshot(updateReqVO)));
            return;
        }
        // 1.0 已启用的工艺路线，不允许操作
        routeService.validateRouteNotEnable(updateReqVO.getRouteId());
        // 1.1 校验存在
        MesProRouteProductDO saved = routeProductMapper.selectById(updateReqVO.getId());
        validateRouteProductExists(saved);
        if (!Objects.equals(saved.getRouteId(), updateReqVO.getRouteId())) {
            throw exception(PRO_ROUTE_PRODUCT_ITEM_DUPLICATE);
        }
        if (!Objects.equals(saved.getItemId(), updateReqVO.getItemId())) {
            lockAvailableItem(saved.getItemId());
        }
        // 1.2 校验产品唯一性
        checkOtherRouteBinding(updateReqVO.getRouteId(), updateReqVO.getItemId());
        validateItemUnique(updateReqVO.getId(), updateReqVO.getItemId());

        // 2. 更新
        MesProRouteProductDO updateObj = BeanUtils.toBean(updateReqVO, MesProRouteProductDO.class);
        routeProductMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteRouteProduct(Long id, Long routeVersionId) {
        // 1.1 校验存在
        MesProRouteProductDO routeProduct = routeProductMapper.selectById(id);
        validateRouteProductExists(routeProduct);
        MesProRouteVersionDO candidateVersion = requireDraftCandidateVersion(routeVersionId, routeProduct.getRouteId());
        if (candidateVersion != null) {
            Map<String, Object> products = resolveRouteProductsSnapshot(candidateVersion, routeProduct.getRouteId());
            products.remove(String.valueOf(routeProduct.getItemId()));
            routeCandidateConfigService.saveConfigSnapshot(candidateVersion.getId(), PRODUCTS_CONFIG_KEY, products);
            routeCandidateConfigService.saveConfigSnapshot(candidateVersion.getId(), "productBoms",
                    buildRouteProductBomsSnapshotWithoutProduct(candidateVersion, routeProduct.getRouteId(),
                            routeProduct.getItemId()));
            return;
        }
        // 1.2 已启用的工艺路线，不允许操作
        routeService.validateRouteNotEnable(routeProduct.getRouteId());

        lockAvailableItem(routeProduct.getItemId());
        // 2.1 级联删除关联的 BOM
        routeProductBomService.deleteRouteProductBomByRouteIdAndProductId(routeProduct.getRouteId(), routeProduct.getItemId());
        // 2.2 删除产品关联
        routeProductMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteCandidateRouteProduct(Long routeId, Long itemId, Long routeVersionId) {
        MesProRouteVersionDO candidateVersion = requireDraftCandidateVersion(routeVersionId, routeId);
        Map<String, Object> products = resolveRouteProductsSnapshot(candidateVersion, routeId);
        if (products.remove(String.valueOf(itemId)) == null) {
            throw exception(PRO_ROUTE_PRODUCT_NOT_EXISTS);
        }
        routeCandidateConfigService.saveConfigSnapshot(candidateVersion.getId(), PRODUCTS_CONFIG_KEY, products);
        routeCandidateConfigService.saveConfigSnapshot(candidateVersion.getId(), "productBoms",
                buildRouteProductBomsSnapshotWithoutProduct(candidateVersion, routeId, itemId));
    }

    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.craft.MesProCraftService craftService;
    @Resource
    private cn.iocoder.yudao.module.mes.service.audit.MesVersionOperateLogService versionOperateLogService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unbindRouteProduct(Long routeId, Long itemId) {
        craftService.lockCatalog();
        if (routeMapper.selectByIdForUpdate(routeId) == null) {
            throw exception(PRO_ROUTE_NOT_EXISTS);
        }
        lockAvailableItem(itemId);
        List<MesProRouteVersionDO> versions = routeVersionMapper.selectListByRouteIdForUpdate(routeId);
        // 已送审的内容不能在审批期间改写；解绑本身不创建审批。
        for (MesProRouteVersionDO version : versions) {
            if (Set.of("PENDING_APPROVAL", "READY_TO_PUBLISH").contains(version.getLifecycleStatus())) {
                throw exception(PRO_ROUTE_VERSION_CANDIDATE_NOT_PUBLISHABLE,
                        version.getId(), version.getLifecycleStatus());
            }
        }
        MesProRouteProductDO formal = routeProductMapper.selectByItemId(itemId);
        boolean found = formal != null && Objects.equals(formal.getRouteId(), routeId);
        List<Object> before = new ArrayList<>();
        if (found) before.add(buildProductSnapshot(formal));
        for (MesProRouteVersionDO version : versions) {
            if (!Boolean.TRUE.equals(version.getActive()) && !"DRAFT".equals(version.getLifecycleStatus())) continue;
            Map<String, Object> products = resolveRouteProductsSnapshot(version, routeId);
            if (products.remove(String.valueOf(itemId)) == null) continue;
            found = true;
            before.add(Map.of("versionId", version.getId(), "snapshot", version.getRouteSnapshotJson()));
            JSONObject snapshot = JSON.parseObject(version.getRouteSnapshotJson());
            JSONObject configs = snapshot.getJSONObject("configSnapshots");
            if (configs == null) throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, version.getId());
            configs.put(PRODUCTS_CONFIG_KEY, products);
            configs.put("productBoms", buildRouteProductBomsSnapshotWithoutProduct(version, routeId, itemId));
            MesProRouteVersionDO update = new MesProRouteVersionDO();
            update.setId(version.getId());
            MesProRouteVersionSnapshotIdentityWriter.apply(update,
                    MesProRouteVersionSnapshotIdentityWriter.toSnapshotJson(snapshot));
            routeVersionMapper.updateById(update);
        }
        if (!found) throw exception(PRO_ROUTE_PRODUCT_NOT_EXISTS);
        routeProductBomService.deleteRouteProductBomByRouteIdAndProductId(routeId, itemId);
        if (formal != null && Objects.equals(formal.getRouteId(), routeId)) routeProductMapper.deleteById(formal.getId());
        versionOperateLogService.unbindRouteProduct(routeId, itemId, before);
    }

    private void validateRouteProductExists(MesProRouteProductDO routeProduct) {
        if (routeProduct == null) {
            throw exception(PRO_ROUTE_PRODUCT_NOT_EXISTS);
        }
    }

    @Resource
    private cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper itemMapper;

    @Override
    public Set<Long> getOtherRouteItemIds(Long routeId) {
        Set<Long> occupied = new java.util.HashSet<>(routeProductMapper.selectOtherRouteFormalItemIds(routeId));
        for (String ids : routeProductMapper.selectOtherRouteVersionItemIds(routeId)) {
            if (ids != null) {
                occupied.addAll(JSON.parseArray(ids, Long.class));
            }
        }
        occupied.addAll(migrationMapper.lastUnboundByOtherRoutes(routeId));
        return occupied;
    }

    private void lockAvailableItem(Long itemId) {
        if (itemMapper.selectByIdForUpdate(itemId) == null) {
            throw exception(MD_ITEM_NOT_EXISTS);
        }
        if (migrationMapper.lockOpenByItem(itemId) != null) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                    "产品已有迁移草稿或正在审批，请先处理迁移单");
        }
    }

    private void checkOtherRouteBinding(Long routeId, Long itemId) {
        lockAvailableItem(itemId);
        if (getOtherRouteItemIds(routeId).contains(itemId)) {
            throw exception(PRO_ROUTE_PRODUCT_ITEM_DUPLICATE);
        }
    }

    private void validateItemUnique(Long id, Long itemId) {
        MesProRouteProductDO existing = routeProductMapper.selectByItemId(itemId);
        if (existing == null) {
            return;
        }
        if (ObjUtil.notEqual(existing.getId(), id)) {
            throw exception(PRO_ROUTE_PRODUCT_ITEM_DUPLICATE);
        }
    }

    private Map<String, Object> buildRouteProductBomsSnapshotForProductCopy(MesProRouteVersionDO candidateVersion,
                                                                            Long routeId,
                                                                            Long sourceProductId,
                                                                            Long targetProductId) {
        Map<String, Object> productBoms = resolveRouteProductBomsSnapshot(candidateVersion, routeId);
        boolean copiedFromSnapshot = false;
        for (Object value : List.copyOf(productBoms.values())) {
            Map<String, Object> bom = normalizeProductBomSnapshot(value);
            if (Objects.equals(String.valueOf(bom.get("productId")), String.valueOf(sourceProductId))) {
                putCopiedProductBomSnapshot(productBoms, bom, targetProductId);
                copiedFromSnapshot = true;
            }
        }
        if (copiedFromSnapshot) {
            return productBoms;
        }
        for (MesProRouteProductBomDO sourceBom : routeProductBomMapper.selectListByRouteIdAndProductId(
                routeId, sourceProductId)) {
            putCopiedProductBomSnapshot(productBoms, buildProductBomSnapshot(sourceBom), targetProductId);
        }
        return productBoms;
    }

    private Map<String, Object> buildRouteProductBomsSnapshotWithoutProduct(MesProRouteVersionDO candidateVersion,
                                                                            Long routeId,
                                                                            Long productId) {
        Map<String, Object> productBoms = resolveRouteProductBomsSnapshot(candidateVersion, routeId);
        productBoms.entrySet().removeIf(entry -> Objects.equals(
                String.valueOf(normalizeProductBomSnapshot(entry.getValue()).get("productId")),
                String.valueOf(productId)));
        return productBoms;
    }

    private void putCopiedProductBomSnapshot(Map<String, Object> productBoms, Map<String, Object> sourceBom,
                                             Long targetProductId) {
        Map<String, Object> targetBom = new LinkedHashMap<>(sourceBom);
        targetBom.put("id", null);
        targetBom.put("productId", targetProductId);
        productBoms.put(buildProductBomSnapshotKey(targetBom.get("processId"), targetBom.get("productId"),
                targetBom.get("itemId")), targetBom);
    }

    private Map<String, Object> buildProductBomSnapshot(MesProRouteProductBomDO bomDO) {
        Map<String, Object> bom = new LinkedHashMap<>();
        bom.put("id", bomDO.getId());
        bom.put("routeId", bomDO.getRouteId());
        bom.put("processId", bomDO.getProcessId());
        bom.put("productId", bomDO.getProductId());
        bom.put("itemId", bomDO.getItemId());
        bom.put("quantity", bomDO.getQuantity());
        bom.put("remark", bomDO.getRemark());
        return bom;
    }

    private Map<String, Object> resolveRouteProductBomsSnapshot(MesProRouteVersionDO candidateVersion, Long routeId) {
        Map<String, Object> productBoms = new LinkedHashMap<>();
        Object snapshot = resolveConfigSnapshot(candidateVersion, "productBoms");
        if (snapshot instanceof JSONObject bomsByKey) {
            for (Map.Entry<String, Object> entry : bomsByKey.entrySet()) {
                productBoms.put(entry.getKey(), normalizeProductBomSnapshot(entry.getValue()));
            }
        } else if (snapshot instanceof JSONArray bomList) {
            for (Object value : bomList) {
                Map<String, Object> bom = normalizeProductBomSnapshot(value);
                productBoms.put(buildProductBomSnapshotKey(bom.get("processId"), bom.get("productId"),
                        bom.get("itemId")), bom);
            }
        }
        if (!productBoms.isEmpty()) {
            return productBoms;
        }
        for (MesProRouteProductBomDO bom : routeProductBomMapper.selectList(routeId, null, null)) {
            productBoms.put(buildProductBomSnapshotKey(bom.getProcessId(), bom.getProductId(), bom.getItemId()),
                    buildProductBomSnapshot(bom));
        }
        return productBoms;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> normalizeProductBomSnapshot(Object value) {
        if (value instanceof JSONObject bom) {
            return new LinkedHashMap<>(bom);
        }
        return JSON.parseObject(JSON.toJSONString(value), LinkedHashMap.class);
    }

    private String buildProductBomSnapshotKey(Object processId, Object productId, Object itemId) {
        return String.valueOf(processId) + ":" + productId + ":" + itemId;
    }

    @Override
    public MesProRouteProductDO getRouteProduct(Long id) {
        return routeProductMapper.selectById(id);
    }

    @Override
    public MesWorkOrderRoutePin getOrderPin(Long workOrderId) {
        return routeProductMapper.selectOrderPin(workOrderId);
    }

    @Override
    public MesProRouteProductDO getRouteProductByItemId(Long itemId) {
        return routeProductMapper.selectByItemId(itemId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Long saveRouteProductByItem(Long itemId, Long routeId) {
        if (routeId != null) return bindUnassignedItem(itemId, routeId, null);
        lockAvailableItem(itemId);
        MesProRouteProductDO existing = routeProductMapper.selectByItemId(itemId);
        if (existing == null) return null;
        routeService.validateRouteNotEnable(existing.getRouteId());
        routeProductBomService.deleteRouteProductBomByRouteIdAndProductId(existing.getRouteId(), itemId);
        routeProductMapper.deleteById(existing.getId());
        return null;
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Long saveQaRegulationRouteProductByItem(Long itemId, Long routeId) {
        if (routeId == null || routeMapper.selectById(routeId) == null) throw exception(PRO_ROUTE_NOT_EXISTS);
        if (routeVersionMapper.selectActiveByRouteId(routeId) == null) {
            throw exception(PRO_ROUTE_VERSION_ACTIVE_NOT_EXISTS, routeId);
        }
        return bindUnassignedItem(itemId, routeId, "QA 规程手动绑定");
    }

    // 产品侧和 QA 入口只能首次关联或重复选择原路线，不得删除原 BOM 后直接改线。
    private Long bindUnassignedItem(Long itemId, Long routeId, String remark) {
        checkOtherRouteBinding(routeId, itemId);
        MesProRouteProductDO existing = routeProductMapper.selectByItemId(itemId);
        if (existing != null) {
            if (!Objects.equals(existing.getRouteId(), routeId)) throw exception(PRO_ROUTE_PRODUCT_ITEM_DUPLICATE);
            return existing.getId();
        }
        MesProRouteProductDO product = MesProRouteProductDO.builder().routeId(routeId).itemId(itemId)
                .quantity(1).productionTime(BigDecimal.ONE).timeUnitType("MINUTE").remark(remark).build();
        if (routeProductMapper.insert(product) != 1) throw new IllegalStateException("产品关联未保存");
        return product.getId();
    }

    @Override
    public List<MesProRouteProductDO> getRouteProductListByRouteId(Long routeId) {
        return routeProductMapper.selectListByRouteId(routeId);
    }

    @Override
    public List<MesProRouteProductDO> getRouteProductListByRouteId(Long routeId, Long routeVersionId) {
        if (routeVersionId == null) {
            return getRouteProductListByRouteId(routeId);
        }
        MesProRouteVersionDO routeVersion = requireReadableRouteVersion(routeVersionId, routeId);
        Object snapshot = resolveConfigSnapshot(routeVersion, PRODUCTS_CONFIG_KEY);
        if (!(snapshot instanceof JSONObject) && !(snapshot instanceof JSONArray)) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
        }
        Map<String, Object> products = new LinkedHashMap<>();
        if (snapshot instanceof JSONObject productsByKey) {
            for (Object value : productsByKey.values()) {
                if (collectProductSnapshot(products, value, routeVersionId)) {
                    throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
                }
            }
        } else {
            for (Object value : (JSONArray) snapshot) {
                if (collectProductSnapshot(products, value, routeVersionId)) {
                    throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
                }
            }
        }
        if (products.isEmpty()) {
            return List.of();
        }
        Map<Long, MesProRouteProductDO> formalProducts = new LinkedHashMap<>();
        for (MesProRouteProductDO formalProduct : routeProductMapper.selectListByRouteId(routeId)) {
            formalProducts.put(formalProduct.getItemId(), formalProduct);
        }
        List<MesProRouteProductDO> result = new ArrayList<>(products.size());
        for (Object value : products.values()) {
            Map<String, Object> product = normalizeProductSnapshot(value, routeVersionId);
            Long itemId = requireProductSnapshotLong(product.get("itemId"), routeVersionId);
            MesProRouteProductDO routeProduct = buildRouteProductFromSnapshot(routeId, routeVersionId, product);
            MesProRouteProductDO formalProduct = formalProducts.get(itemId);
            if (formalProduct != null) {
                routeProduct.setId(formalProduct.getId());
                routeProduct.setCreateTime(formalProduct.getCreateTime());
            }
            result.add(routeProduct);
        }
        return result;
    }

    private MesProRouteVersionDO requireReadableRouteVersion(Long routeVersionId, Long routeId) {
        MesProRouteVersionDO routeVersion = routeVersionMapper.selectById(routeVersionId);
        if (routeVersion == null) {
            throw exception(PRO_ROUTE_VERSION_NOT_EXISTS, routeVersionId);
        }
        if (!Objects.equals(routeVersion.getRouteId(), routeId)
                || !READABLE_ROUTE_VERSION_STATUSES.contains(routeVersion.getLifecycleStatus())) {
            throw exception(PRO_ROUTE_VERSION_CANDIDATE_NOT_PUBLISHABLE,
                    routeVersion.getId(), routeVersion.getLifecycleStatus());
        }
        return routeVersion;
    }

    private MesProRouteProductDO buildRouteProductFromSnapshot(
            Long routeId, Long routeVersionId, Map<String, Object> product) {
        MesProRouteProductDO result = new MesProRouteProductDO();
        result.setRouteId(routeId);
        result.setItemId(requireProductSnapshotLong(product.get("itemId"), routeVersionId));
        result.setQuantity(toInteger(product.get("quantity"), routeVersionId));
        result.setProductionTime(toBigDecimal(product.get("productionTime"), routeVersionId));
        result.setTimeUnitType(product.get("timeUnitType") == null ? null : String.valueOf(product.get("timeUnitType")));
        result.setRemark(product.get("remark") == null ? null : String.valueOf(product.get("remark")));
        return result;
    }

    private Long requireProductSnapshotLong(Object value, Long routeVersionId) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text && StrUtil.isNotBlank(text)) {
            try {
                return Long.valueOf(text);
            } catch (NumberFormatException ignored) {
                throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
            }
        }
        throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
    }

    private Integer toInteger(Object value, Long routeVersionId) {
        if (value == null) {
            return null;
        }
        try {
            return value instanceof Number number ? number.intValue() : Integer.valueOf(String.valueOf(value));
        } catch (NumberFormatException ignored) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
        }
    }

    private BigDecimal toBigDecimal(Object value, Long routeVersionId) {
        if (value == null) {
            return null;
        }
        try {
            return value instanceof BigDecimal decimal ? decimal : new BigDecimal(String.valueOf(value));
        } catch (NumberFormatException ignored) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersionId);
        }
    }

    @Override
    public void deleteRouteProductByRouteId(Long routeId) {
        routeProductMapper.deleteByRouteId(routeId);
    }

}
