package cn.iocoder.yudao.module.mes.job.md;

import cn.iocoder.yudao.framework.quartz.core.handler.JobHandler;
import cn.iocoder.yudao.framework.tenant.core.job.TenantJob;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTriggerTypeEnum;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTypeEnum;
import cn.iocoder.yudao.module.erp.service.product.sync.ErpKingdeeProductSyncResult;
import cn.iocoder.yudao.module.erp.service.product.sync.ErpKingdeeProductSyncService;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCommand;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRuntimeService;
import cn.iocoder.yudao.module.erp.service.sync.admin.ErpKingdeeFullSyncHandler;
import cn.iocoder.yudao.module.mes.service.md.item.sync.MesKingdeeItemSyncResult;
import cn.iocoder.yudao.module.mes.service.md.item.sync.MesKingdeeItemSyncService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

@Component("kingdeeProductItemSyncJob")
@Slf4j
@RequiredArgsConstructor
public class KingdeeProductItemSyncJob implements JobHandler, ErpKingdeeFullSyncHandler, cn.iocoder.yudao.module.erp.service.sync.admin.ErpKingdeeResumableSyncHandler {
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.mes.service.md.item.sync.ProductWindowCheckpoint windowCheckpoint;

    @Override public String executeResume(Long runId) {
        if (runId==null || runId<=0) throw new IllegalArgumentException("续传任务编号无效");
        syncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder().syncType(ErpKingdeeSyncTypeEnum.PRODUCT)
            .triggerType(ErpKingdeeSyncTriggerTypeEnum.FULL).pageTransactions(true).resumeRunId(runId).build(),
            c -> windowCheckpoint.execute(c.getRunId(),c.getWindowStart(),c.getWindowEnd()));
        return "ERP物料窗口补缺续传完成：" + runId;
    }

    private final ErpKingdeeProductSyncService productSyncService;
    private final MesKingdeeItemSyncService itemSyncService;
    private final ErpKingdeeSyncRuntimeService syncRuntimeService;

    @Override
    @TenantJob(failOnError = true)
    public String execute(String param) {
        if (param != null && param.startsWith(RESUME_SYNC_JOB_PREFIX)) return executeResume(Long.valueOf(param.substring(RESUME_SYNC_JOB_PREFIX.length())));
        if (param != null && param.startsWith(WINDOW_SYNC_JOB_PREFIX)) {
            return executeWindowSync(param);
        }
        if (ErpKingdeeFullSyncHandler.FULL_SYNC_JOB_PARAM.equals(param)) {
            return executeFullSync();
        }
        LocalDateTime windowEnd = LocalDateTime.now();
        AtomicReference<ErpKingdeeProductSyncResult> productResultReference = new AtomicReference<>();
        AtomicReference<MesKingdeeItemSyncResult> itemResultReference = new AtomicReference<>();
        syncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder()
                .syncType(ErpKingdeeSyncTypeEnum.PRODUCT)
                .pageTransactions(true)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.AUTO)
                .windowEnd(windowEnd)
                .build(), context -> {
            ErpKingdeeProductSyncResult productResult = productSyncService.syncProductsModifiedBetween(
                    context.getWindowStart(), context.getWindowEnd());
            productResultReference.set(productResult);
            List<String> changedProductCodes = changedProductCodes(productResult);
            MesKingdeeItemSyncResult itemResult = itemSyncService.syncItemsByProductCodes(changedProductCodes);
            itemResultReference.set(itemResult);
            return ErpKingdeeSyncRunResult.success(context.getWindowEnd(),
                    productResult.getCreatedCount() + itemResult.getCreatedCount(),
                    productResult.getUpdatedCount() + itemResult.getUpdatedCount() + itemResult.getDisabledCount(),
                    productResult.getSkippedCount() + itemResult.getSkippedCount(),
                    0);
        });
        ErpKingdeeProductSyncResult productResult = productResultReference.get();
        MesKingdeeItemSyncResult itemResult = itemResultReference.get();
        return String.format("ERP product item sync: productsCreated=%d, productsUpdated=%d, productsSkipped=%d, "
                        + "itemsCreated=%d, itemsUpdated=%d, itemsDisabled=%d, itemsSkipped=%d",
                productResult.getCreatedCount(), productResult.getUpdatedCount(), productResult.getSkippedCount(),
                itemResult.getCreatedCount(), itemResult.getUpdatedCount(), itemResult.getDisabledCount(),
                itemResult.getSkippedCount());
    }

    @Override
    public String executeFullSync() {
        LocalDateTime windowEnd = LocalDateTime.now();
        return executeFullSync(null, windowEnd);
    }

    @Override
    public String executeFullSync(LocalDateTime windowStart, LocalDateTime windowEnd) {
        if (windowStart != null) {
            var result = syncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder().syncType(ErpKingdeeSyncTypeEnum.PRODUCT)
                .pageTransactions(true).triggerType(ErpKingdeeSyncTriggerTypeEnum.FULL).forceInitialWindowStart(true)
                .initialWindowStart(windowStart.withNano(0)).windowEnd(windowEnd.withNano(0)).build(),
                c -> windowCheckpoint.execute(c.getRunId(),c.getWindowStart(),c.getWindowEnd()));
            return String.format("ERP物料窗口补缺：新增=%d，更新=%d，跳过=%d",result.getCreatedCount(),result.getUpdatedCount(),result.getSkippedCount());
        }
        long fullStarted = System.nanoTime();
        log.info("[material-full] stage=job-start tenant={}", cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getTenantId());
        AtomicReference<ErpKingdeeProductSyncResult> productResultReference = new AtomicReference<>();
        AtomicReference<MesKingdeeItemSyncResult> itemResultReference = new AtomicReference<>();
        syncRuntimeService.executeSync(ErpKingdeeSyncCommand.builder()
                .syncType(ErpKingdeeSyncTypeEnum.PRODUCT)
                .pageTransactions(true)
                .triggerType(ErpKingdeeSyncTriggerTypeEnum.FULL)
                .forceInitialWindowStart(windowStart != null)
                .initialWindowStart(windowStart)
                .windowEnd(windowEnd)
                .build(), context -> {
            ErpKingdeeProductSyncResult productResult = windowStart == null ? productSyncService.syncProducts()
                    : productSyncService.syncProductsFullSkipExisting(context.getWindowStart(), context.getWindowEnd());
            log.info("[material-full] stage=erp-committed-mes-start created={} skipped={}", productResult.getCreatedCount(), productResult.getSkippedCount());
            // ERP commits before MES. Include existing ERP rows so a retry repairs
            // MES even when the previous run failed after the ERP commit.
            LinkedHashSet<String> fullProductCodes = new LinkedHashSet<>(changedProductCodes(productResult));
            fullProductCodes.addAll(productResult.getSkippedProductCodes());
            fullProductCodes.removeAll(productResult.getDeletedProductCodes());
            // Orders and targeted imports can add ERP masters outside the approved-material
            // source query. A complete refresh must propagate those existing masters too.
            MesKingdeeItemSyncResult itemResult = windowStart == null
                    ? itemSyncService.syncCurrentErpProducts()
                    : itemSyncService.syncItemsByProductCodes(fullProductCodes);
            log.info("[material-full] stage=mes-committed created={} updated={} skipped={}", itemResult.getCreatedCount(), itemResult.getUpdatedCount(), itemResult.getSkippedCount());
            productResultReference.set(productResult);
            itemResultReference.set(itemResult);
            return ErpKingdeeSyncRunResult.success(windowStart == null ? context.getWindowEnd() : null,
                    productResult.getCreatedCount() + itemResult.getCreatedCount(),
                    productResult.getUpdatedCount() + itemResult.getUpdatedCount() + itemResult.getDisabledCount(),
                    productResult.getSkippedCount() + itemResult.getSkippedCount(), 0);
        });
        ErpKingdeeProductSyncResult productResult = productResultReference.get();
        MesKingdeeItemSyncResult itemResult = itemResultReference.get();
        log.info("[material-full] stage=job-complete elapsedMs={}", (System.nanoTime() - fullStarted) / 1_000_000);
        return String.format("ERP product full sync: productsCreated=%d, productsSkipped=%d, itemsCreated=%d",
                productResult.getCreatedCount(), productResult.getSkippedCount(), itemResult.getCreatedCount());
    }

    private List<String> changedProductCodes(ErpKingdeeProductSyncResult productResult) {
        LinkedHashSet<String> codes = new LinkedHashSet<>();
        codes.addAll(productResult.getCreatedProductCodes());
        codes.addAll(productResult.getUpdatedProductCodes());
        return new ArrayList<>(codes);
    }

}
