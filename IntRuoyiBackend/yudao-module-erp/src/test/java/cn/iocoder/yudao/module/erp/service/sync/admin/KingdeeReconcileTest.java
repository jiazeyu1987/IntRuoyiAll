package cn.iocoder.yudao.module.erp.service.sync.admin;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class KingdeeReconcileTest {
    @Test void requestedKeysUseScopedClientAndNeverLoadAllMaterials() {
        var config = org.mockito.Mockito.mock(cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService.class);
        var client = org.mockito.Mockito.mock(cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeMaterialClient.class);
        var products = org.mockito.Mockito.mock(cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductMapper.class);
        var sync = org.mockito.Mockito.mock(cn.iocoder.yudao.module.erp.service.product.sync.ErpKingdeeProductSyncService.class);
        var lock = org.mockito.Mockito.mock(cn.iocoder.yudao.module.erp.service.config.ErpKingdeeSourceLock.class);
        var props = new cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProperties();
        org.mockito.Mockito.when(config.getEffectiveProperties()).thenReturn(props);
        org.mockito.Mockito.when(client.fetchMaterialsForReconciliation(props,List.of("A"))).thenReturn(List.of());
        org.mockito.Mockito.when(products.selectListByBarCodes(List.of("A"))).thenReturn(List.of());
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(186L);
        try {
            var controller = new cn.iocoder.yudao.module.erp.controller.admin.sync.KingdeeReconcileController(config,client,products,sync,lock);
            var report = controller.check(new cn.iocoder.yudao.module.erp.controller.admin.sync.KingdeeReconcileController.Query(List.of("A"),null)).getData();
            assertEquals("SOURCE_MISSING",report.rows().get(0).status());
            org.mockito.Mockito.verify(client).fetchMaterialsForReconciliation(props,List.of("A"));
            org.mockito.Mockito.verify(client,org.mockito.Mockito.never()).fetchMaterials(org.mockito.ArgumentMatchers.any());
            org.mockito.Mockito.verifyNoInteractions(sync);
        } finally { cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear(); }
    }
    @Test void duplicateIsNeverEligibleForFill() {
        var row = new KingdeeReconcile.Row("A","name",null);
        var result = KingdeeReconcile.compare(List.of("A","B"),List.of(row,row),List.of());
        assertEquals("DUPLICATE",result.get(0).status());
        assertEquals("SOURCE_MISSING",result.get(1).status());
    }
    @Test void comparesOnlyRequestedKeysAndReportsField() {
        var source = new KingdeeReconcile.Row("A","name",null);
        var local = new KingdeeReconcile.Row("A","old",null);
        assertEquals(List.of("名称"),KingdeeReconcile.compare(List.of("A"),List.of(source),List.of(local)).get(0).fields());
        assertThrows(IllegalArgumentException.class, () -> KingdeeReconcile.compare(List.of("B"),List.of(source),List.of()));
    }
    @Test void comparesBothSidesWithoutTreatingLocalOnlyAsDeletableOrFillable() {
        var a = new KingdeeReconcile.Row("A","source",null);
        var b = new KingdeeReconcile.Row("B","local",null);
        var results = KingdeeReconcile.compare(List.of("A","B"),List.of(a),List.of(b));
        assertEquals(List.of("LOCAL_MISSING","SOURCE_MISSING"),results.stream().map(KingdeeReconcile.Difference::status).toList());
    }}
