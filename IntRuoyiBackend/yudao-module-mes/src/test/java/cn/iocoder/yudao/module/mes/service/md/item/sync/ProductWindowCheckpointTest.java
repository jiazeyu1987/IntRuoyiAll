package cn.iocoder.yudao.module.mes.service.md.item.sync;
import cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncCheckpointDO;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductMapper;
import cn.iocoder.yudao.module.erp.service.product.ErpProductUnitService;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
import cn.iocoder.yudao.module.erp.service.product.sync.ErpKingdeeProductSyncService;
import cn.iocoder.yudao.module.erp.service.purchase.sync.*;
import cn.iocoder.yudao.module.erp.service.sync.runtime.*;
import java.util.List;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class ProductWindowCheckpointTest {
    @Test void committedMirrorPrefixNeverReplaysErpOrReadsLiveSources() {
        var store=mock(ProductSnapshotStore.class);
        var cp=mock(ErpKingdeeSyncCheckpointService.class);
        var config=mock(ErpKingdeeConfigService.class);
        var client=mock(ErpKingdeeMaterialClient.class);
        var erp=mock(ErpKingdeeProductSyncService.class);
        var mes=mock(MesKingdeeItemSyncService.class);
        var products=mock(ErpProductMapper.class);
        var service=new ProductWindowCheckpoint(store,cp,config,client,erp,mes,products,mock(ErpProductUnitService.class));
        var p=new ErpKingdeeProperties(); p.setBaseUrl("example");p.setAcctId("A");
        when(config.getEffectiveProperties()).thenReturn(p);
        var saved=ErpKingdeeSyncCheckpointDO.builder().cursorJson("MES:1").exhausted(false).build();
        when(cp.get(7L)).thenReturn(saved);
        when(cp.open(eq(7L),anyString(),eq("WINDOW_SKIP"))).thenReturn(saved);
        when(store.exists(eq(7L),anyString())).thenReturn(true);
        when(store.read(eq(7L),anyString())).thenReturn(List.of("committed"));
        ErpKingdeeOrderSyncContext.setRunId(7L);
        try { service.execute(7L,LocalDateTime.now().minusHours(1),LocalDateTime.now()); }
        finally { ErpKingdeeOrderSyncContext.clear(); }
        verifyNoInteractions(erp,mes,client,products);
        verify(cp).finish(7L); verify(store).discardCompleted(7L);
    }
    @Test void auditedErpRejectionSkipsOnlyThatKeyAndNeverQueriesLocalWithEmptyKeys() {
        var store=mock(ProductSnapshotStore.class);
        var cp=mock(ErpKingdeeSyncCheckpointService.class);
        var config=mock(ErpKingdeeConfigService.class);
        var erp=mock(ErpKingdeeProductSyncService.class);
        var mes=mock(MesKingdeeItemSyncService.class);
        var products=mock(ErpProductMapper.class);
        var units=mock(ErpProductUnitService.class);
        var service=new ProductWindowCheckpoint(store,cp,config,mock(ErpKingdeeMaterialClient.class),erp,mes,products,units);
        var p=new ErpKingdeeProperties(); p.setBaseUrl("test");p.setAcctId("A");
        when(config.getEffectiveProperties()).thenReturn(p);
        var saved=ErpKingdeeSyncCheckpointDO.builder().cursorJson("ERP:1").exhausted(false).build();
        when(cp.get(7L)).thenReturn(saved); when(cp.open(eq(7L),anyString(),eq("WINDOW_SKIP"))).thenReturn(saved);
        when(store.exists(7L,"ERP")).thenReturn(true);
        when(store.failedErpKeys(7L)).thenReturn(java.util.Set.of("BAD"));
        when(store.read(7L,"ERP")).thenReturn(List.of("[{\"materialNumber\":\"BAD\"}]"));
        ErpKingdeeOrderSyncContext.setRunId(7L);
        try { service.execute(7L,LocalDateTime.now().minusHours(1),LocalDateTime.now()); }
        finally { ErpKingdeeOrderSyncContext.clear(); }
        verify(store).save(7L,"MES",List.of()); verifyNoInteractions(erp,mes,products,units);
        verify(cp).finish(7L);
    }
    @Test void resumeExcludesOnlyConfirmedDeletionsFromMirror() {
        var store = mock(ProductSnapshotStore.class);
        var cp = mock(ErpKingdeeSyncCheckpointService.class);
        var config = mock(ErpKingdeeConfigService.class);
        var products = mock(ErpProductMapper.class);
        var mes = mock(MesKingdeeItemSyncService.class);
        var service = new ProductWindowCheckpoint(store, cp, config, mock(ErpKingdeeMaterialClient.class),
                mock(ErpKingdeeProductSyncService.class), mes, products, mock(ErpProductUnitService.class));
        var properties = new ErpKingdeeProperties();
        properties.setBaseUrl("test");
        properties.setAcctId("A");
        when(config.getEffectiveProperties()).thenReturn(properties);
        var saved = ErpKingdeeSyncCheckpointDO.builder().cursorJson("ERP:1").exhausted(false).build();
        when(cp.get(7L)).thenReturn(saved);
        when(cp.open(eq(7L), anyString(), eq("WINDOW_SKIP"))).thenReturn(saved);
        when(store.exists(7L, "ERP")).thenReturn(true);
        when(store.read(7L, "ERP")).thenReturn(List.of("[{\"materialNumber\":\"REMOVED\"}]"));
        when(products.hasDeletedBarCode("REMOVED")).thenReturn(false, true);
        ErpKingdeeOrderSyncContext.setRunId(7L);
        try {
            var end = LocalDateTime.now();
            assertThrows(IllegalStateException.class, () -> service.execute(7L, end.minusHours(1), end));
            verify(cp, never()).finish(7L);
            service.execute(7L, end.minusHours(1), end);
        } finally {
            ErpKingdeeOrderSyncContext.clear();
        }
        verify(store).save(7L, "MES", List.of());
        verifyNoInteractions(mes);
        verify(cp).finish(7L);
    }

    @Test void invalidOrdinalCannotSkipWork() {
        assertThrows(IllegalStateException.class,()->ProductWindowCheckpoint.position("ERP:3","ERP",2));
        assertThrows(IllegalStateException.class,()->ProductWindowCheckpoint.position("MES:1","ERP",2));
    }
}
