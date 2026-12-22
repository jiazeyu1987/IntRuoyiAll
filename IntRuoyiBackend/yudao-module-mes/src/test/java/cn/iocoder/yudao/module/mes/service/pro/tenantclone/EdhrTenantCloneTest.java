package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import cn.iocoder.yudao.module.erp.service.tenantcopy.BusinessTenantProvisioner.Destination;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteSnapshotCanonicalizer;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class EdhrTenantCloneTest {
    private final MesProRouteSnapshotCanonicalizer canonical = new MesProRouteSnapshotCanonicalizer();
    private static final String ROUTE = """
            {"routeId":11,"id":11,"routeVersionId":10,"configSnapshots":{
              "flowGraph":{"routeId":11,"nodes":[{"routeProcessId":12,"processId":13,"sopFileUrl":null,"workstationId":14}]},
              "products":{"15":{"routeId":11,"itemId":15}},
              "routeStartProductionLeaders":[{"candidateSourceType":"USERS","candidateSourceIds":[16],"productionLineId":11}],
              "scheduleConfigs":{"12":{"id":17,"routeVersionId":10,"routeProcessId":12,"creator":"16"}},
              "batchUseConfigs":[{"routeProcessId":12,"batchRecordBindingSnapshotExplicit":true,
                "batchRecordReports":[],"formBindings":[],"outputMaterialIds":[2125979368110449833],
                "outputMaterialQuantityFactors":{"2125979368110449833":3.125}}]}}
            """;
    private static final String QA = "{\"regulationId\":20,\"dccProjectCodeId\":21}";

    private EdhrRecipe parse(String route) {
        return new EdhrRecipe(canonical,11,route,canonical.sha256(route));
    }

    @Test void nestedFormalReferencesUseTargetIdsExactlyOnceAndPreserveClientKeys() {
        String snapshot=ROUTE.replace("\"creator\":\"16\"","\"creator\":\"16\",\"processId\":13")
                .replace("\"formBindings\":[]","""
                        "formBindings":[],"metadata":{"routeProcessId":12,"processId":13,
                        "links":[{"nextRouteProcessId":12,"clientRouteProcessId":-99}]}
                        """);
        var result=parse(snapshot).publish((table,source) -> {
            if (EdhrForms.STEP.equals(table)) assertEquals(12L,source);
            if ("mes_pro_process".equals(table)) assertEquals(13L,source);
            return source+100;
        },122,Map.of(12L,117L));
        var tree=EdhrRecipe.parse(result.json()).path("configSnapshots");
        assertEquals(113,tree.at("/scheduleConfigs/112/processId").longValue());
        assertEquals(117,tree.at("/scheduleConfigs/112/id").longValue());
        var metadata=tree.at("/batchUseConfigs/0/metadata");
        assertEquals(112,metadata.path("routeProcessId").longValue());
        assertEquals(113,metadata.path("processId").longValue());
        assertEquals(112,metadata.at("/links/0/nextRouteProcessId").longValue());
        assertEquals(-99,metadata.at("/links/0/clientRouteProcessId").longValue());
        assertTrue(canonical.validate(111L,result.json()).ready());
    }

    @Test void bomUsesProjectedRowAndCompositeMaterialKey() {
        String bom="""
                {"id":71,"processId":13,"productId":15,"itemId":18,"routeId":11,"quantity":0.123456789}
                """;
        for (String collection:List.of("["+bom+"]","{\"13:15:18\":"+bom+"}")) {
            String route=ROUTE.replace("\"products\":","\"productBoms\":"+collection+",\"products\":");
            var recipe=parse(route);
            assertTrue(recipe.items().containsAll(Set.of(15L,18L)));
            List<EdhrSourceGraph.Table> tables=new ArrayList<>();
            for (String table:List.of("mes_pro_route_product",EdhrForms.CONFIG,"mes_pro_route_process_flow_edge",
                    "mes_pro_route_process_flow_boundary_edge","mes_pro_route_process_flow_layout"))
                tables.add(new EdhrSourceGraph.Table(table,List.of(),Map.of(),Set.of()));
            var row=new HashMap<String,Object>(Map.of("id",72L,"process_id",13L,"product_id",15L,"item_id",18L,
                    "quantity",new java.math.BigDecimal("0.123456789")));
            tables.add(new EdhrSourceGraph.Table(EdhrRecipe.BOM,List.of(row),Map.of(),Set.of()));
            recipe.bindProjections(tables);
            var published=recipe.publish((table,id) -> id+100,122,Map.of(12L,117L));
            var boms=EdhrRecipe.tree(published.json()).at("/configSnapshots/productBoms");
            var mapped=boms.isArray()?boms.get(0):boms.get("113:115:118");
            assertEquals(172L,mapped.get("id").asLong());
            assertEquals(111L,mapped.get("routeId").asLong());
            assertEquals(118L,mapped.get("itemId").asLong());
            assertEquals("0.123456789",mapped.get("quantity").asText());
            row.put("quantity",1);
            assertThrows(ErpOperationRejectedException.class,()->parse(route).bindProjections(tables));
            row.put("item_id",19L);
            assertThrows(ErpOperationRejectedException.class,()->parse(route).bindProjections(tables));
        }
    }

    @Test void attachmentOwnersUseSeparateRoleAndUserIdentities() {
        String owners="""
                "batchRecordAttachmentOwners":[{"candidateSourceType":"ROLE","candidateSourceIds":[16]},
                {"candidateSourceType":"USERS","candidateSourceIds":[16]}],
                """;
        var recipe=parse(ROUTE.replace("\"products\":",owners+"\"products\":"));
        var published=recipe.publish((table,id) -> table.equals("system_role")?id+200:id+100,122,Map.of(12L,117L));
        var mapped=EdhrRecipe.tree(published.json()).at("/configSnapshots/batchRecordAttachmentOwners");
        assertEquals(216L,mapped.at("/0/candidateSourceIds/0").asLong());
        assertEquals(116L,mapped.at("/1/candidateSourceIds/0").asLong());
    }

    @Test void sopSnapshotRequiresIndependentFileAndNewDigest() {
        String old="/admin-api/infra/file/2/get/mes/route-sop/old.pdf";
        String next="/admin-api/infra/file/3/get/tenant-copy/8/unique/new.pdf";
        String route=ROUTE.replace("\"sopFileUrl\":null","\"sopFileUrl\":\""+old+"\"");
        var recipe=parse(route);
        var destination=new Destination(8,Map.of());
        assertThrows(ErpOperationRejectedException.class,()->new EdhrRowCopy(null,7,destination,1).file(old));
        assertThrows(ErpOperationRejectedException.class,()->new EdhrRowCopy(null,7,destination,1,Map.of(old,old)).file(old));
        var files=new EdhrRowCopy(null,7,destination,1,Map.of(old,next));
        var ids=new EdhrRecipe.Ids() {
            @Override public String file(String url) { return files.file(url); }
            @Override public long get(String table,long id) { return id+100; }
        };
        var result=recipe.publish(ids,122,Map.of(12L,117L));
        assertEquals(next,EdhrRecipe.tree(result.json()).at("/configSnapshots/flowGraph/nodes/0/sopFileUrl").textValue());
        assertFalse(result.json().contains(old));
        assertEquals(canonical.sha256(result.json()),result.digest());
    }

    @Test void remapsPublishedIdsIncludingNumericKeysWithoutRounding() throws Exception {
        var recipe = parse(ROUTE);
        EdhrRecipe.Ids ids = (table,id) -> id + 100;
        var published = recipe.publish(ids,122,Map.of(12L,117L));
        assertTrue(canonical.validate(111L,published.json()).ready());
        assertEquals(canonical.sha256(published.json()),published.digest());
        var json = new ObjectMapper();
        var root = json.readTree(published.json());
        assertEquals(122,root.path("routeVersionId").asLong());
        var configs = root.path("configSnapshots");
        assertEquals(115,configs.at("/products/115/itemId").asInt());
        assertEquals(117,configs.at("/scheduleConfigs/112/id").asLong());
        assertEquals("116",configs.at("/scheduleConfigs/112/creator").asText());
        assertEquals(116,configs.at("/routeStartProductionLeaders/0/candidateSourceIds/0").asLong());
        assertEquals(2125979368110449933L,configs.at("/batchUseConfigs/0/outputMaterialIds/0").asLong());
        assertEquals("3.125",configs.at("/batchUseConfigs/0/outputMaterialQuantityFactors/2125979368110449933").asText());
        assertEquals(121,json.readTree(EdhrRecipe.qa(EdhrRecipe.parse(QA),ids)).path("dccProjectCodeId").asInt());
        assertEquals(published,recipe.publish(ids,122,Map.of(12L,117L)));
    }

    @Test void decimalReferencesAreExactInPreviewAndRepublishedSnapshot() {
        String route=ROUTE.replace("[16]","[\"16\"]").replace("\"workstationId\":14","\"workstationId\":\"14\"")
                .replace("[2125979368110449833]","[\"2125979368110449833\", \"9223372036854775807\"]");
        var recipe=parse(route);
        assertEquals(Set.of(15L,2125979368110449833L,Long.MAX_VALUE),recipe.items());
        var preview=recipe.publish((table,id) -> id,10,Map.of(12L,17L));
        assertEquals(recipe.items(),parse(preview.json()).items());
        var result=recipe.publish((table,id) -> id==Long.MAX_VALUE ? 501L : id+100,122,Map.of(12L,117L));
        var configs=EdhrRecipe.parse(result.json()).path("configSnapshots");
        assertEquals(114,configs.at("/flowGraph/nodes/0/workstationId").longValue());
        assertEquals(116,configs.at("/routeStartProductionLeaders/0/candidateSourceIds/0").longValue());
        assertEquals(2125979368110449933L,configs.at("/batchUseConfigs/0/outputMaterialIds/0").longValue());
        assertEquals(501,configs.at("/batchUseConfigs/0/outputMaterialIds/1").longValue());
        assertTrue(canonical.validate(111L,result.json()).ready());
        assertEquals(canonical.sha256(result.json()),result.digest());
    }

    @Test void rejectsNonCanonicalReferencesWithLocationButWithoutRawContent() {
        for (String value:List.of("0","-3","1.5","1e2","true","null","{}","[]","9223372036854775808",
                "\"\"","\"0\"","\"-1\"","\"01\"","\"+1\"","\" 1\"","\"1 \"","\"1.0\"","\"1e2\"",
                "\"9223372036854775808\"","\"private-value\"")) {
            String route=ROUTE.replace("[2125979368110449833]","[15,"+value+"]");
            var error=assertThrows(ErpOperationRejectedException.class,() -> parse(route),value);
            assertTrue(error.getMessage().contains("batchUseConfigs 工序 12.outputMaterialIds[1]"),error.getMessage());
            assertFalse(error.getMessage().contains("private-value"));
        }
        String missing=ROUTE.replace("\"batchRecordReports\":[]","\"batchRecordReports\":[{}]");
        var error=assertThrows(ErpOperationRejectedException.class,() -> parse(missing));
        assertTrue(error.getMessage().contains("工序 12 batchRecordReports[0].routeBindingId"));
        assertTrue(error.getMessage().contains("MISSING"));
    }

    @Test void formalGraphAndProductIdentitiesStillRequireJsonIntegers() {
        for (String field:List.of("routeId","routeProcessId","processId","itemId")) {
            String route=ROUTE.replaceFirst("\""+field+"\":(\\d+)","\""+field+"\":\"$1\"");
            assertNotEquals(ROUTE,route);
            assertThrows(ErpOperationRejectedException.class,() -> parse(route));
        }
    }

    @Test void activeVersionRequiresBothArraysButNotTheDraftEditorFlag() {
        String active=ROUTE.replace("\"batchRecordBindingSnapshotExplicit\":true,", "");
        assertNotEquals(ROUTE,active);
        assertEquals(0,parse(active).forms.records());
        assertEquals(0,parse(active).forms.slots());
        assertThrows(ErpOperationRejectedException.class,() -> parse(active.replace("formBindings","missingSlots")));
        assertThrows(ErpOperationRejectedException.class,() -> parse(active.replace("batchRecordReports","missingReports")));
        assertThrows(ErpOperationRejectedException.class,() -> parse(active.replace("\"batchRecordReports\":[]",
                "\"batchRecordReports\":[],\"reportId\":\"legacy-only\"")));
    }

    @Test void emptyLeaderAndBatchConfigurationRemainEmpty() {
        var root=EdhrRecipe.parse(ROUTE.replace("[16]","[]"));
        ((com.fasterxml.jackson.databind.node.ObjectNode)root.get("configSnapshots")).putArray("batchUseConfigs");
        var recipe=parse(root.toString());
        var mapped=EdhrRecipe.parse(recipe.publish((table,id) -> id+100,122,Map.of(12L,117L)).json());
        assertEquals(EdhrRecipe.tree("[]"),mapped.at("/configSnapshots/routeStartProductionLeaders/0/candidateSourceIds"));
        assertEquals(EdhrRecipe.tree("[]"),mapped.at("/configSnapshots/batchUseConfigs"));
    }

    @Test void refusesMissingOrUnsupportedDependenciesRatherThanDroppingBindings() {
        for (String field : List.of("batchRecordReports","formBindings")) {
            String changed = ROUTE.replace(field + "\":[]",field + "\":[{\"reportId\":22}]");
            assertThrows(ErpOperationRejectedException.class,() -> parse(changed));
        }
        assertThrows(ErpOperationRejectedException.class,() -> parse(ROUTE.replace("formBindings","unbound")));
        assertThrows(ErpOperationRejectedException.class,() -> parse(ROUTE.replace("batchRecordReports","notExplicit")));
        assertThrows(ErpOperationRejectedException.class,() -> new EdhrRecipe(canonical,11,ROUTE,"stale"));
        assertThrows(ErpOperationRejectedException.class,() -> parse(ROUTE).publish((table,id) -> id,122,Map.of()));
    }

    @Test void sharedMachineryAndQaStaySeparateFromTeamDeviceIds() throws Exception {
        String route=ROUTE.replace("\"configSnapshots\":{","\"configSnapshots\":{\"sharedSourceSnapshots\":{\"DEVICE:91\":{\"id\":91,\"workshopId\":4,\"machineryTypeId\":5}},");
        String qa="""
                {"processes":[{"items":[{"equipmentOptions":[{"equipmentId":91}]},
                 {"equipmentOptions":{"$ref":"$.processes[0].items[0].equipmentOptions"}}]}]}
                """;
        var recipe=parse(route);
        EdhrRecipe.Ids ids=(table,id) -> table.equals("mes_dv_machinery")?id+300:id+100;
        var published=EdhrRecipe.parse(recipe.publish(ids,122,Map.of(12L,117L)).json());
        assertEquals(391,published.at("/configSnapshots/sharedSourceSnapshots/DEVICE:391/id").longValue());
        assertEquals(104,published.at("/configSnapshots/sharedSourceSnapshots/DEVICE:391/workshopId").longValue());
        var inspection=EdhrRecipe.parse(EdhrRecipe.qa(EdhrRecipe.parse(qa),ids));
        assertEquals(391,inspection.at("/processes/0/items/0/equipmentOptions/0/equipmentId").longValue());
        assertEquals("$.processes[0].items[0].equipmentOptions",inspection.at("/processes/0/items/1/equipmentOptions/$ref").asText());
        assertThrows(ErpOperationRejectedException.class,() -> EdhrRecipe.collectMachines(EdhrRecipe.parse(qa.replace("items[0]","items[8]")),new TreeSet<>()));
        assertThrows(ErpOperationRejectedException.class,() -> parse(route.replace("DEVICE:91","DEVICE:92")));
    }

    @Test void tenantLibrariesArePreservedButExtraBusinessProjectsStillFailVerification() {
        var ds = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
        var db = new JdbcTemplate(ds);
        db.execute("CREATE TABLE dcc_project_code(id BIGINT AUTO_INCREMENT PRIMARY KEY, tenant_id BIGINT, library_scope VARCHAR(32), deleted INT)");
        db.update("INSERT INTO dcc_project_code(tenant_id,library_scope,deleted) VALUES(1,'PROJECT',0),(2,'QMS',0),(2,'GENERAL',0)");
        var source = db.queryForList("SELECT * FROM dcc_project_code WHERE tenant_id=1");
        var projects = new EdhrSourceGraph.Table("dcc_project_code", source, Map.of(), Set.of());
        var fields = List.of("tenant_id", "library_scope", "deleted");
        var destination = new Destination(2, Map.of());
        new EdhrRowCopy(db, 1, destination, 7).write(projects, fields);
        assertEquals(List.of("GENERAL", "PROJECT", "QMS"), db.queryForList(
                "SELECT library_scope FROM dcc_project_code WHERE tenant_id=2 ORDER BY library_scope", String.class));
        assertThrows(ErpOperationRejectedException.class, () -> new EdhrRowCopy(db, 1, destination, 7).write(projects, fields));
    }

    @Test void generatedIdsAreUsedAndAnUnresolvedReferenceRollsBackEarlierInserts() {
        var ds = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
        var db = new JdbcTemplate(ds);
        db.execute("CREATE TABLE step(id BIGINT AUTO_INCREMENT PRIMARY KEY,tenant_id BIGINT,leader_id BIGINT,deleted INT)");
        db.update("INSERT INTO step(id,tenant_id,leader_id,deleted) VALUES(10,1,40,0)");
        var rows = db.queryForList("SELECT * FROM step WHERE tenant_id=1");
        var table = new EdhrSourceGraph.Table("step",rows,Map.of("leader_id","system_users"),Set.of());
        var copy = new EdhrRowCopy(db,1,new Destination(2,Map.of("system_users",Map.of(40L,50L))),7);
        var tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        assertThrows(ErpOperationRejectedException.class,() -> tx.executeWithoutResult(status -> {
            copy.write(table,List.of("tenant_id","leader_id","deleted"));
            long id = copy.get("step",10L);
            assertNotEquals(10L,id);
            assertEquals(50L,db.queryForObject("SELECT leader_id FROM step WHERE tenant_id=2 AND id=?",Long.class,id));
            copy.get("step",99);
        }));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM step WHERE tenant_id=2",Integer.class));
        assertEquals(40L,db.queryForObject("SELECT leader_id FROM step WHERE tenant_id=1",Long.class));
    }
}
