package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import cn.iocoder.yudao.module.erp.service.tenantcopy.ErpTenantCopyTable;
import cn.iocoder.yudao.module.mes.service.pro.tenantclone.BusinessCopyCatalog.Scope;
import cn.iocoder.yudao.module.mes.service.pro.tenantclone.BusinessTenantCopyService.Request;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class BusinessTenantCopyTest {
    @Test void acceptsArbitrarySelectedBusinessRowWithoutOrder() {
        for (long source : List.of(73L, 621L)) {
            var r = new Request(source,"新业务租户",List.of(Scope.ACCOUNTS),null,null,false,null);
            assertTrue(BusinessCopyCatalog.select(r.selection()).isEmpty());
        }
        assertThrows(ErpOperationRejectedException.class, () -> new Request(7,"新租户",List.of(Scope.ERP),null,null,false,null).selection());
        assertThrows(ErpOperationRejectedException.class, () -> new Request(7,"新租户",List.of(Scope.ACCOUNTS),"x",null,false,null).selection());
        assertThrows(ErpOperationRejectedException.class, () -> new Request(7,"新租户",List.of(Scope.ACCOUNTS,Scope.EDHR),"x",null,false,null).selection());
        assertThrows(ErpOperationRejectedException.class, () -> BusinessCopyCatalog.select(Set.of(Scope.ACCOUNTS,Scope.CERTIFICATES)));
    }

    @Test void explicitRouteSelectionIsIndependentOfAnOrder() {
        var scopes=List.of(Scope.ACCOUNTS,Scope.EDHR);
        assertTrue(new Request(7,"新租户",scopes,null,"RT-A",false,null).selection().contains(Scope.EDHR));
        assertTrue(new Request(7,"新租户",scopes,null,null,true,null).selection().contains(Scope.EDHR));
        assertThrows(ErpOperationRejectedException.class,() -> new Request(7,"新租户",scopes,null,null,false,null).selection());
        assertThrows(ErpOperationRejectedException.class,() -> new Request(7,"新租户",scopes,null,"RT-A",true,null).selection());
        assertThrows(ErpOperationRejectedException.class,() -> new Request(7,"新租户",scopes,"A",null,true,null).selection());
        assertThrows(ErpOperationRejectedException.class,() -> new Request(7,"新租户",List.of(Scope.ACCOUNTS),null,null,true,null).selection());
    }

    @Test void everyCombinationIsOrderedAndHasOnlyDeclaredDependencies() {
        for (int mask=0;mask<(1<<Scope.values().length);mask++) {
            var scopes=EnumSet.of(Scope.ACCOUNTS);
            for (var scope:Scope.values()) if ((mask & 1<<scope.ordinal())!=0) scopes.add(scope);
            if (scopes.contains(Scope.CERTIFICATES) && !scopes.containsAll(Set.of(Scope.DOCUMENT_RULES,Scope.PRODUCTS))) continue;
            var seen=new HashSet<>(Set.of("system_users","system_post","system_dept","system_role","infra_file"));
            for (ErpTenantCopyTable t:BusinessCopyCatalog.select(scopes)) {
                assertTrue(seen.add(t.table()),t.table());
                for (String target:t.references().values())
                    assertTrue(seen.contains(target) || BusinessReferences.rules().containsKey(target) || target.equals("@url"), t.table()+":"+target);
            }
            assertEquals(scopes.contains(Scope.ERP),seen.contains("erp_stock_record"));
            assertEquals(scopes.contains(Scope.SHOWROOM),seen.contains("showroom_product_revision_attachment"));
            assertEquals(scopes.contains(Scope.SHOWROOM),seen.contains("showroom_hall_item"));
            assertEquals(scopes.contains(Scope.SHOWROOM),seen.contains("showroom_hall_product"));
            assertFalse(seen.contains("showroom_product_frozen_hall_mapping"));
            assertFalse(seen.contains("erp_kingdee_table_auto_sync_plan"));
        }
    }

    @Test void disambiguatesLedgerTypesAndApprovers() {
        var rules=BusinessReferences.rules();
        var ledger=Map.<String,Object>of("biz_type",50,"biz_id",4L,"biz_item_id",4L);
        assertEquals(9L,rules.get("@stock").remap(ledger,"biz_item_id",(table,id)->{assertEquals("erp_sale_out_items",table);return id+5;}));
        assertEquals("19,29",rules.get("@candidate").remap(Map.of("candidate_source_type","DEPT","candidate_source_ids","9,19"),
                "candidate_source_ids",(table,id)->{assertEquals("system_dept",table);return id+10;}));
        assertThrows(ErpOperationRejectedException.class,()->rules.get("@subject").remap(Map.of("subject_type","UNSUPPORTED","subject_id",2),"subject_id",(table,id)->id));
    }

    @Test void certificateBindingsKeepTypeAndLargeIds() {
        var rule=BusinessReferences.rules().get("@certificateJson");
        String json="{\"source\":\"CONFIRMED\",\"relationId\":\"2125979368110449833\",\"productCatalogId\":3}";
        assertEquals(json.replace("9833","9834").replace(":3}",":4}"),rule.remap(Map.of("facts_json",json),"facts_json",(table,id)->id+1));
        assertThrows(ErpOperationRejectedException.class,()->rule.remap(Map.of("facts_json","{\"otherId\":7}"),"facts_json",(table,id)->id));
    }
}
