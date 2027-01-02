package cn.iocoder.yudao.module.mes.service.pro.workorder.sync;

import cn.iocoder.yudao.module.erp.service.product.sync.ErpKingdeeProductSyncService;
import cn.iocoder.yudao.module.erp.service.sale.sync.ErpKingdeeSaleOrderSyncService;
import cn.iocoder.yudao.module.erp.service.production.kingdee.ErpKingdeeProductionPickListService;
import cn.iocoder.yudao.module.erp.service.production.kingdee.ErpKingdeeProductionReplenishmentListService;
import cn.iocoder.yudao.module.erp.service.stock.kingdee.ErpKingdeeInventoryListService;
import cn.iocoder.yudao.module.erp.service.stock.sync.ErpKingdeeStockSyncService;
import cn.iocoder.yudao.module.mes.service.md.item.kingdee.MesKingdeeBomListService;
import cn.iocoder.yudao.module.mes.service.md.item.sync.MesKingdeeItemSyncService;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTypeEnum;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTriggerTypeEnum;
import cn.iocoder.yudao.module.erp.service.sync.runtime.*;
import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import jakarta.annotation.Resource;
import org.springframework.transaction.annotation.Propagation;
import java.util.concurrent.atomic.AtomicReference;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID;

@Service
@RequiredArgsConstructor
public class MesErpCodeSyncService {

    private final ErpKingdeeProductSyncService productService;
    private final ErpKingdeeStockSyncService stockService;
    private final ErpKingdeeInventoryListService inventoryService;
    private final MesKingdeeBomListService bomService;
    private final MesKingdeeProductionMaterialListSyncService materialListService;
    private final ErpKingdeeProductionPickListService pickListService;
    private final ErpKingdeeProductionReplenishmentListService replenishmentListService;
    private final MesKingdeeProductionOrderSyncService productionOrderService;
    private final MesKingdeeItemSyncService itemSyncService;
    private final ErpKingdeeSaleOrderSyncService saleOrderService;

    @Resource
    private ErpKingdeeSyncRuntimeService kingdeeSyncRuntimeService;

    // Targeted reads must not advance the incremental watermark or start a full sync.
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public Result sync(String syncType, String rawCode) {
        String code = rawCode.trim();
        if (code.isEmpty() || code.length() > 100 || code.chars().anyMatch(Character::isISOControl)) {
            throw failure("请输入有效的唯一编号");
        }
        if (!List.of("PRODUCT", "STOCK", "INVENTORY_DETAIL", "BOM", "PRODUCTION_MATERIAL_LIST",
                "PRODUCTION_PICK_LIST", "PRODUCTION_REPLENISHMENT_LIST", "PRODUCTION_ORDER", "SALE_ORDER").contains(syncType)) {
            throw failure("不支持的ERP同步类型：" + syncType);
        }
        if ("PRODUCTION_ORDER".equals(syncType)) {
            try {
                return syncBusiness(syncType, code);
            } catch (ErpOperationRejectedException rejected) {
                RuntimeException error = failure(rejected.getMessage());
                error.initCause(rejected);
                throw error;
            }
        }
        AtomicReference<Result> result = new AtomicReference<>();
        kingdeeSyncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder().pageTransactions(true)
                .syncType(ErpKingdeeSyncTypeEnum.valueOf("INVENTORY_DETAIL".equals(syncType) ? "STOCK" : syncType))
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.MANUAL).targetCode(code).build(), context -> {
            Result synced = syncBusiness(syncType, code);
            result.set(synced);
            return ErpKingdeeSyncRunResult.success(null, 0, synced.syncedCount(), 0, 0);
        });
        return result.get();
    }

    private Result syncBusiness(String syncType, String code) {
        int count = switch (syncType) {
            case "PRODUCT" -> {
                var result = productService.syncProductsByNumbers(List.of(code));
                if (result.getDeletedProductCodes().contains(code)) {
                    throw failure("该物料已在本地删除，同步已跳过，编号：" + code);
                }
                int productCount = result.getCreatedCount() + result.getUpdatedCount() + result.getSkippedCount();
                if (productCount > 0) {
                    // ERP 已存在但 MES 缺失的物料也需要补齐，才能用于路线产品绑定。
                    itemSyncService.syncItemsByProductCodes(List.of(code));
                }
                yield productCount;
            }
            case "STOCK" -> stockService.syncByCode(code);
            case "INVENTORY_DETAIL" -> inventoryService.syncByCode(code);
            case "BOM" -> bomService.syncByCode(code);
            case "PRODUCTION_MATERIAL_LIST" -> materialListService.syncByCode(code);
            case "PRODUCTION_PICK_LIST" -> pickListService.syncByCode(code);
            case "PRODUCTION_REPLENISHMENT_LIST" -> replenishmentListService.syncByCode(code);
            case "PRODUCTION_ORDER" -> productionOrderService.syncByCode(code);
            case "SALE_ORDER" -> saleOrderService.syncByCode(code);
            default -> throw failure("不支持的ERP同步类型：" + syncType);
        };
        if (count == 0) {
            throw failure("未找到可同步的数据。已在本地删除的记录会自动跳过。编号：" + code);
        }
        return new Result(syncType, code, count);
    }

    private RuntimeException failure(String message) {
        return exception0(KINGDEE_PURCHASE_ORDER_RESPONSE_INVALID.getCode(), message);
    }

    public record Result(String syncType, String code, int syncedCount) {}
}
