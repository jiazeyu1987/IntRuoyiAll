package cn.iocoder.yudao.module.erp.service.product.sync;

import java.time.LocalDateTime;
import java.util.Collection;

public interface ErpKingdeeProductSyncService {

    ErpKingdeeProductSyncResult createMissingMaterial(cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeMaterial material);
    void retrySingleMaterial(String code);

    ErpKingdeeProductSyncResult createMissingMaterialCheckpoint(cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeMaterial material, String cursor);
    ErpKingdeeProductSyncResult syncProducts();

    ErpKingdeeProductSyncResult syncProductsFullSkipExisting();

    ErpKingdeeProductSyncResult syncProductsFullSkipExisting(LocalDateTime windowStart, LocalDateTime windowEnd);

    ErpKingdeeProductSyncResult syncProductsModifiedBetween(LocalDateTime windowStart, LocalDateTime windowEnd);

    ErpKingdeeProductSyncResult syncProductsByNumbers(Collection<String> materialNumbers);

}
