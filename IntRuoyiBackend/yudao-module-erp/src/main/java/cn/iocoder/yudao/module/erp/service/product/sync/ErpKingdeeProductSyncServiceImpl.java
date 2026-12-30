package cn.iocoder.yudao.module.erp.service.product.sync;

import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductCategoryDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductUnitDO;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductCategoryMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductUnitMapper;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeMaterial;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeMaterialClient;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.time.LocalDateTime;


@Service
@Slf4j
@Validated
@RequiredArgsConstructor
public class ErpKingdeeProductSyncServiceImpl implements ErpKingdeeProductSyncService {

    @Resource
    private ErpKingdeeSyncItemExecutor itemExecutor;

    private final ErpKingdeeMaterialClient materialClient;
    private final ErpKingdeeConfigService kingdeeConfigService;
    private final ErpProductMapper productMapper;
    private final ErpProductCategoryMapper productCategoryMapper;
    private final ErpProductUnitMapper productUnitMapper;

    @Override
    public ErpKingdeeProductSyncResult syncProducts() {
        ErpKingdeeProperties kingdeeProperties = kingdeeConfigService.getEffectiveProperties();
        kingdeeProperties.validateProductSyncConfig();
        List<ErpKingdeeMaterial> materials = materialClient.fetchMaterials(kingdeeProperties);
        return syncMaterials(materials, false);
    }

    @Override
    public ErpKingdeeProductSyncResult syncProductsFullSkipExisting() {
        return syncProductsFullSkipExisting(null, null);
    }

    @Override
    public ErpKingdeeProductSyncResult syncProductsFullSkipExisting(LocalDateTime windowStart, LocalDateTime windowEnd) {
        ErpKingdeeProperties kingdeeProperties = kingdeeConfigService.getEffectiveProperties();
        kingdeeProperties.validateProductSyncConfig();
        List<ErpKingdeeMaterial> materials = (windowStart == null ? materialClient.fetchMaterials(kingdeeProperties)
                : materialClient.fetchMaterialsModifiedBetween(kingdeeProperties, windowStart, windowEnd));
        return syncMaterials(materials, true);
    }

    @Override
    public ErpKingdeeProductSyncResult syncProductsModifiedBetween(LocalDateTime windowStart, LocalDateTime windowEnd) {
        ErpKingdeeProperties kingdeeProperties = kingdeeConfigService.getEffectiveProperties();
        kingdeeProperties.validateProductSyncConfig();
        List<ErpKingdeeMaterial> materials =
                materialClient.fetchMaterialsModifiedBetween(kingdeeProperties, windowStart, windowEnd);
        return syncMaterials(materials, false);
    }

    @Override
    public ErpKingdeeProductSyncResult syncProductsByNumbers(Collection<String> materialNumbers) {
        ErpKingdeeProperties kingdeeProperties = kingdeeConfigService.getEffectiveProperties();
        kingdeeProperties.validateProductSyncConfig();
        List<ErpKingdeeMaterial> materials = materialClient.fetchMaterialsByNumbers(kingdeeProperties, materialNumbers);
        return syncMaterials(materials, false);
    }

    @Override public ErpKingdeeProductSyncResult createMissingMaterial(ErpKingdeeMaterial material) { return syncMaterials(List.of(material), true); }
    @Override
    public void retrySingleMaterial(String code) {
        if (code == null || code.isBlank() || !code.equals(code.strip())) {
            throw new IllegalArgumentException("原物料编码为空或含首尾空格");
        }
        var properties = kingdeeConfigService.getEffectiveProperties();
        properties.validateProductSyncConfig();
        var material = materialClient.fetchUniqueMaterialByNumber(properties, code);
        if (material == null || !code.equals(material.getMaterialNumber())) throw new IllegalStateException("返回物料编码不匹配");
        var result = syncMaterials(List.of(material), false);
        if (result.getCreatedCount() + result.getUpdatedCount() + result.getSkippedCount() != 1) {
            throw new IllegalStateException("未确认单条物料的同步结果");
        }
    }

    private ErpKingdeeProductSyncResult syncMaterials(List<ErpKingdeeMaterial> materials,
                                                      boolean skipExisting) {
        return syncMaterials(materials, skipExisting, null);
    }

    @Override
    public ErpKingdeeProductSyncResult createMissingMaterialCheckpoint(ErpKingdeeMaterial material, String cursor) {
        return syncMaterials(List.of(material), true, Objects.requireNonNull(cursor));
    }

    private ErpKingdeeProductSyncResult syncMaterials(List<ErpKingdeeMaterial> materials, boolean skipExisting, String cursor) {
        long writeStarted = System.nanoTime();
        if (skipExisting) log.info("[material-full] stage=prepare-write tenant={} fetched={}", cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getTenantId(), materials.size());
        Map<String, ErpKingdeeMaterial> materialsByNumber = new LinkedHashMap<>();
        java.util.Set<String> duplicates = new java.util.HashSet<>();
        for (ErpKingdeeMaterial material : materials) {
            if (material == null || StrUtil.isBlank(material.getMaterialNumber())) {
                throw new IllegalStateException("Material source has no reliable identity");
            }
            if (materialsByNumber.putIfAbsent(material.getMaterialNumber(), material) != null) {
                duplicates.add(material.getMaterialNumber());
            }
        }
        List<ErpProductDO> existingProducts = productMapper.selectListByBarCodes(materialsByNumber.keySet());
        if (skipExisting) log.info("[material-full] stage=existing-products-loaded unique={} existing={}", materialsByNumber.size(), existingProducts.size());
        Map<String, ErpProductDO> existingProductMap = new LinkedHashMap<>();
        for (ErpProductDO product : existingProducts) {
            existingProductMap.put(product.getBarCode(), product);
        }

        ErpKingdeeProductSyncResult result = new ErpKingdeeProductSyncResult();
        for (ErpKingdeeMaterial material : materialsByNumber.values()) {
            java.util.function.Supplier<String> work = () -> {
                        if (duplicates.contains(material.getMaterialNumber())) {
                            throw new IllegalArgumentException("Duplicate material code: " + material.getMaterialNumber());
                        }
                        ErpProductDO existingProduct = existingProductMap.get(material.getMaterialNumber());
                        if (existingProduct == null && productMapper.hasDeletedBarCode(material.getMaterialNumber())) {
                            return "deleted";
                        }
                        if (existingProduct != null && Boolean.TRUE.equals(existingProduct.getManualCreated())) {
                            throw new ErpKingdeeSyncDataException("与本地新建物料编号重复，已保留本地物料：" + material.getMaterialNumber());
                        }
                        if (skipExisting && existingProduct != null) {
                            return "skipped";
                        }
                        // Caches are scoped to one transaction: a rolled-back category/unit must never leak.
                        Long categoryId = ensureCategoryId(material, new LinkedHashMap<>(), !skipExisting);
                        Long unitId = ensureUnitId(material, new LinkedHashMap<>());
                        Integer status = resolveStatus(material);
                        if (existingProduct == null) {
                            productMapper.insert(buildCreateProduct(material, categoryId, unitId, status));
                            return "created";
                        }
                        ErpProductDO update = buildUpdateProduct(existingProduct, material, categoryId, unitId, status);
                        if (update == null) {
                            return "skipped";
                        }
                        if (productMapper.updateErpMaterialSnapshot(update) != 1) {
                            throw new IllegalStateException("material snapshot update failed: " + update.getId());
                        }
                        return "updated";
                    };
            java.util.function.Function<String,ErpKingdeeSyncRunResult> counts = outcome -> ErpKingdeeSyncRunResult.success(null,
                            "created".equals(outcome) ? 1 : 0,
                            "updated".equals(outcome) ? 1 : 0,
                            "skipped".equals(outcome) || "deleted".equals(outcome) ? 1 : 0, 0);
            var item = cursor == null ? itemExecutor.execute(material.getMaterialNumber(),material.getMaterialNumber(),"PRODUCT",work,counts)
                : itemExecutor.executeAtCursor(material.getMaterialNumber(),material.getMaterialNumber(),"PRODUCT",work,counts,cursor);
            if (item.succeeded()) {
                switch (item.value()) {
                    case "created" -> result.addCreated(material.getMaterialNumber());
                    case "updated" -> result.addUpdated(material.getMaterialNumber());
                    case "deleted" -> result.addDeleted(material.getMaterialNumber());
                    case "skipped" -> result.addSkipped(material.getMaterialNumber());
                    default -> throw new IllegalStateException("Unknown material synchronization outcome");
                }
            }
        }
        return result;
    }

    private ErpProductDO buildCreateProduct(ErpKingdeeMaterial material,
                                            Long categoryId,
                                            Long unitId,
                                            Integer status) {
        ErpProductDO product = new ErpProductDO();
        product.setName(material.getMaterialName());
        product.setBarCode(material.getMaterialNumber());
        product.setCategoryId(categoryId);
        product.setUnitId(unitId);
        product.setStatus(status);
        product.setStandard(StrUtil.emptyToNull(material.getSpecification()));
        product.setSourceCreateTime(material.getSourceCreateTime());
        return product;
    }

    private ErpProductDO buildUpdateProduct(ErpProductDO existingProduct,
                                            ErpKingdeeMaterial material,
                                            Long categoryId,
                                            Long unitId,
                                            Integer status) {
        String specification = StrUtil.emptyToNull(material.getSpecification());
        if (Objects.equals(existingProduct.getName(), material.getMaterialName())
                && Objects.equals(existingProduct.getCategoryId(), categoryId)
                && Objects.equals(existingProduct.getUnitId(), unitId)
                && Objects.equals(existingProduct.getStatus(), status)
                && Objects.equals(existingProduct.getStandard(), specification)
                && Objects.equals(existingProduct.getSourceCreateTime(), material.getSourceCreateTime())) {
            return null;
        }
        ErpProductDO update = new ErpProductDO();
        update.setId(existingProduct.getId());
        update.setName(material.getMaterialName());
        update.setCategoryId(categoryId);
        update.setUnitId(unitId);
        update.setStatus(status);
        update.setStandard(specification);
        update.setSourceCreateTime(material.getSourceCreateTime());
        return update;
    }

    private Long ensureCategoryId(ErpKingdeeMaterial material, Map<String, Long> categoryIds, boolean refreshName) {
        return categoryIds.computeIfAbsent(material.getCategoryCode(), key -> {
            ErpProductCategoryDO category = productCategoryMapper.selectByCode(key);
            if (category != null) {
                if (refreshName && !Objects.equals(category.getName(), material.getCategoryName())) {
                    category.setName(material.getCategoryName());
                    if (productCategoryMapper.updateById(category) != 1) {
                        throw new IllegalStateException("material category update failed: " + key);
                    }
                }
                return category.getId();
            }
            category = new ErpProductCategoryDO();
            category.setParentId(ErpProductCategoryDO.PARENT_ID_ROOT);
            category.setName(material.getCategoryName());
            category.setCode(material.getCategoryCode());
            category.setSort(0);
            category.setStatus(CommonStatusEnum.ENABLE.getStatus());
            productCategoryMapper.insert(category);
            return category.getId();
        });
    }

    private Long ensureUnitId(ErpKingdeeMaterial material, Map<String, Long> unitIds) {
        return unitIds.computeIfAbsent(material.getUnitName(), key -> {
            ErpProductUnitDO unit = productUnitMapper.selectByName(key);
            if (unit != null) {
                return unit.getId();
            }
            unit = new ErpProductUnitDO();
            unit.setName(key);
            unit.setStatus(CommonStatusEnum.ENABLE.getStatus());
            productUnitMapper.insert(unit);
            return unit.getId();
        });
    }

    private Integer resolveStatus(ErpKingdeeMaterial material) {
        return switch (StrUtil.nullToEmpty(material.getForbidStatus())) {
            case "A" -> CommonStatusEnum.ENABLE.getStatus();
            case "B" -> CommonStatusEnum.DISABLE.getStatus();
            default -> throw new IllegalArgumentException(
                    "unsupported material forbid status: " + material.getForbidStatus());
        };
    }

}
