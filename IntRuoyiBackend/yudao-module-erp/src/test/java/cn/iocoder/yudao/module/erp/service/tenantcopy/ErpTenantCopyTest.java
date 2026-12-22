package cn.iocoder.yudao.module.erp.service.tenantcopy;

import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeSourceLock;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProperties;
import cn.iocoder.yudao.module.system.dal.dataobject.tenant.TenantDO;
import cn.iocoder.yudao.module.system.service.tenant.TenantService;
import org.junit.jupiter.api.*;
import org.redisson.api.RLock;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

/** Executes inserts/joins/rollback on a real relational DB; no ERP or production DB writes. */
class ErpTenantCopyTest {
    JdbcTemplate jdbc;
    ErpTenantCopyService service;
    TenantService tenants;
    ErpKingdeeConfigService config;
    ErpKingdeeSourceLock locks;
    RLock sourceLock, targetLock;
    ErpKingdeeProperties properties;

    @BeforeEach void prepare() {
        var ds = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID()
            + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = spy(new JdbcTemplate(ds));
        // Minimal fixture of each real table's identity and relationship columns.
        for (var table : ErpTenantCopyCatalog.tables()) {
            Set<String> columns = new LinkedHashSet<>(table.references().keySet());
            columns.addAll(table.resets().keySet());
            if (table.table().equals("erp_kingdee_purchase_order_sync_record")) columns.add("purchase_order_id");
            if (table.table().equals("erp_kingdee_sale_order_sync_record")) columns.add("sale_order_id");
            if (table.table().equals("mes_kingdee_production_order_sync_record")) columns.add("work_order_id");
            StringBuilder ddl = new StringBuilder("CREATE TABLE " + table.table()
                + " (id bigint AUTO_INCREMENT PRIMARY KEY,tenant_id bigint NOT NULL,deleted int DEFAULT 0,"
                + "name varchar(80),source_fid varchar(40),source_entry_id varchar(40),creator varchar(40),updater varchar(40),create_time timestamp,update_time timestamp");
            for (String column : columns) ddl.append(",").append(column).append(" bigint");
            jdbc.execute(ddl.append(")").toString());
        }
        for (String extra : List.of("erp_kingdee_sync_watermark", "erp_kingdee_sync_run", "mes_pro_schedule_order", "mes_pro_process_pool_active_order", "erp_native_history"))
            jdbc.execute("CREATE TABLE " + extra + " (id bigint AUTO_INCREMENT PRIMARY KEY,tenant_id bigint,deleted int DEFAULT 0)");
        jdbc.execute("CREATE TABLE erp_kingdee_product_snapshot (tenant_id bigint NOT NULL,run_id bigint NOT NULL,"
            + "stage varchar(8) NOT NULL,ordinal_no int NOT NULL,payload longtext NOT NULL,"
            + "PRIMARY KEY (tenant_id,run_id,stage,ordinal_no))");
        doReturn(List.of("erp_kingdee_sync_watermark", "erp_kingdee_sync_run", "erp_native_history", "erp_kingdee_product_snapshot"))
            .when(jdbc).queryForList(startsWith("SELECT TABLE_NAME FROM information_schema.COLUMNS"), eq(String.class));
        tenants = mock(TenantService.class);
        when(tenants.getTenant(anyLong())).thenAnswer(call -> new TenantDO().setId(call.getArgument(0))
            .setName("tenant-" + call.getArgument(0)).setPackageId(1L));
        when(tenants.getTenant(1L)).thenReturn(new TenantDO().setId(1L).setPackageId(0L));
        config = mock(ErpKingdeeConfigService.class);
        properties = properties("account-a");
        when(config.getEffectiveProperties()).thenAnswer(call -> properties);
        locks = mock(ErpKingdeeSourceLock.class);
        sourceLock = mock(RLock.class); targetLock = mock(RLock.class);
        when(locks.acquire()).thenAnswer(call -> TenantContextHolder.getRequiredTenantId() == 2L ? sourceLock : targetLock);
        service = new ErpTenantCopyService(jdbc, tenants, config, locks, new DataSourceTransactionManager(ds));
        login(1L);
        TenantContextHolder.setTenantId(1L);
    }

    @AfterEach void cleanup() { SecurityContextHolder.clearContext(); TenantContextHolder.clear(); }

    @Test void bulkCopyRetainsOnlyRequestedLeafIdsAndRejectsMissingOnes() {
        jdbc.update("INSERT INTO erp_kingdee_inventory_list(id,tenant_id) VALUES(11,2),(12,2),(13,4)");
        String name="erp_kingdee_inventory_list";
        var engine=new ErpTenantCopyEngine(jdbc,List.of(ErpTenantCopyTable.of(name,"库存明细")));
        var ids=new HashMap<String,Map<Long,Long>>();
        engine.copy(2,3,"9",ids,Set.of(),Map.of(name,Set.of(12L)),Map.of());
        assertEquals(Set.of(12L),ids.get(name).keySet());
        assertEquals(2,count(name,3));
        var tx=new org.springframework.transaction.support.TransactionTemplate(new DataSourceTransactionManager(jdbc.getDataSource()));
        assertThrows(IllegalStateException.class,()->tx.executeWithoutResult(status ->
                engine.copy(2,5,"9",new HashMap<>(),Set.of(),Map.of(name,Set.of(13L)),Map.of())));
        assertEquals(0,count(name,5));
    }

    @Test void copiesIdentityGraphAndSourceKeysThenAllowsIndependentUpdatesAndMissingRows() {
        seedSales();
        jdbc.update("INSERT INTO erp_kingdee_sync_watermark(tenant_id) VALUES(2)");
        jdbc.update("INSERT INTO erp_kingdee_sync_run(tenant_id) VALUES(2)");
        var preview = service.preview(2, 3);
        assertFalse(preview.copied());
        assertEquals(0L, count("erp_sale_order", 3));
        var result = service.copy(2, 3);
        assertTrue(result.copied());
        long newOrder = id("erp_sale_order", 3);
        long newProduct = id("erp_product", 3);
        assertNotEquals(50, newOrder);
        assertNotEquals(40, newProduct);
        assertEquals(newProduct, jdbc.queryForObject("SELECT product_id FROM erp_sale_order_items WHERE tenant_id=3", Long.class));
        assertEquals(newOrder, jdbc.queryForObject("SELECT order_id FROM erp_sale_order_items WHERE tenant_id=3", Long.class));
        assertEquals(newOrder, jdbc.queryForObject("SELECT sale_order_id FROM erp_kingdee_sale_order_sync_record WHERE tenant_id=3 AND source_fid='F100'", Long.class));
        assertEquals(0L, count("erp_kingdee_sync_watermark", 3));
        assertEquals(0L, count("erp_kingdee_sync_run", 3));
        // A later import matches the target's source identity and updates only its local entity.
        jdbc.update("UPDATE erp_sale_order SET name='target-update' WHERE tenant_id=3 AND id=?", newOrder);
        assertEquals("source-order", jdbc.queryForObject("SELECT name FROM erp_sale_order WHERE tenant_id=2", String.class));
        jdbc.update("INSERT INTO erp_sale_order(tenant_id,name) VALUES(3,'missing-order')");
        assertEquals(2L, count("erp_sale_order", 3));
        assertEquals(1L, count("erp_sale_order", 2));
        verify(sourceLock, times(2)).unlock();
        verify(targetLock, times(2)).unlock();
        assertEquals(1L, TenantContextHolder.getTenantId());
    }

    @Test void remapsParentsEvenWhenParentIdIsAfterChildAndSkipsDeletedAndOtherTenants() {
        jdbc.update("INSERT INTO erp_product_category(id,tenant_id,parent_id,name) VALUES(10,2,20,'child'),(20,2,0,'parent'),(30,4,0,'other')");
        jdbc.update("INSERT INTO erp_product_category(id,tenant_id,deleted,parent_id) VALUES(40,2,1,0)");
        service.copy(2, 3);
        assertEquals(2L, count("erp_product_category", 3));
        assertEquals(jdbc.queryForObject("SELECT id FROM erp_product_category WHERE tenant_id=3 AND name='parent'", Long.class),
            jdbc.queryForObject("SELECT parent_id FROM erp_product_category WHERE tenant_id=3 AND name='child'", Long.class));
    }

    @Test void rejectsExistingDeletedHistoryAndNeverWritesAnything() {
        seedSales();
        jdbc.update("INSERT INTO erp_native_history(tenant_id,deleted) VALUES(3,1)");
        assertTrue(assertThrows(IllegalStateException.class, () -> service.copy(2, 3)).getMessage().contains("已有数据"));
        assertEquals(0L, count("erp_product", 3));
    }

    @Test void compositeKeySnapshotsAllowEmptyTargetAndAreNotCopied() {
        seedSales();
        jdbc.update("INSERT INTO erp_kingdee_product_snapshot VALUES(2,100,'before',0,'{}'),(4,100,'before',0,'{}')");
        var preview = service.preview(2, 3);
        assertEquals(7L, preview.total());
        assertFalse(preview.copied());
        assertEquals(0L, count("erp_product", 3));
        var result = service.copy(2, 3);
        assertTrue(result.copied());
        assertEquals(preview.total(), result.total());
        assertEquals(1L, count("erp_sale_order_items", 3));
        assertEquals(0L, count("erp_kingdee_product_snapshot", 3));
        assertEquals(1L, count("erp_kingdee_product_snapshot", 2));
        assertEquals(1L, count("erp_kingdee_product_snapshot", 4));
    }

    @Test void compositeKeySnapshotHistoryRejectsPreviewAndCopyWithoutWrites() {
        seedSales();
        jdbc.update("INSERT INTO erp_kingdee_product_snapshot VALUES(3,100,'before',0,'{}')");
        assertTrue(assertThrows(IllegalStateException.class, () -> service.preview(2, 3))
            .getMessage().contains("erp_kingdee_product_snapshot"));
        assertTrue(assertThrows(IllegalStateException.class, () -> service.copy(2, 3))
            .getMessage().contains("erp_kingdee_product_snapshot"));
        for (var table : ErpTenantCopyCatalog.tables()) assertEquals(0L, count(table.table(), 3));
        assertEquals(1L, count("erp_kingdee_product_snapshot", 3));
        verify(sourceLock, times(2)).unlock();
        verify(targetLock, times(2)).unlock();
    }

    @Test void rejectsAccountMismatchBeforeAnyWrites() {
        seedSales();
        when(config.getEffectiveProperties()).thenAnswer(call -> properties(TenantContextHolder.getRequiredTenantId() == 2 ? "a" : "b"));
        assertTrue(assertThrows(IllegalStateException.class, () -> service.copy(2, 3)).getMessage().contains("账套"));
        assertEquals(0L, count("erp_product", 3));
    }

    @Test void warehouseGeneratedColumnsAreRecomputedAndOrdinaryValuesArePreserved() {
        jdbc.execute("ALTER TABLE erp_kingdee_warehouse_sync_record ADD COLUMN active_source_flag tinyint"
            + " GENERATED ALWAYS AS (CASE WHEN deleted=0 THEN 1 ELSE NULL END)");
        jdbc.execute("ALTER TABLE erp_kingdee_warehouse_sync_record ADD COLUMN active_warehouse_id bigint"
            + " GENERATED ALWAYS AS (CASE WHEN deleted=0 THEN warehouse_id ELSE NULL END)");
        jdbc.execute("ALTER TABLE erp_kingdee_warehouse_sync_record ADD COLUMN sync_status varchar(20) DEFAULT 'new'");
        jdbc.update("INSERT INTO erp_warehouse(id,tenant_id,name) VALUES(100,2,'source-warehouse')");
        jdbc.update("INSERT INTO erp_kingdee_warehouse_sync_record"
            + "(id,tenant_id,warehouse_id,source_fid,sync_status) VALUES(200,2,100,'W001','synced')");
        var preview = service.preview(2, 3);
        assertEquals(2L, preview.total());
        assertTrue(service.copy(2, 3).copied());
        long targetWarehouse = id("erp_warehouse", 3);
        assertNotEquals(100L, targetWarehouse);
        assertEquals(1, jdbc.queryForObject("SELECT active_source_flag FROM erp_kingdee_warehouse_sync_record WHERE tenant_id=3", Integer.class));
        assertEquals(targetWarehouse, jdbc.queryForObject("SELECT active_warehouse_id FROM erp_kingdee_warehouse_sync_record WHERE tenant_id=3", Long.class));
        assertEquals("W001", jdbc.queryForObject("SELECT source_fid FROM erp_kingdee_warehouse_sync_record WHERE tenant_id=3", String.class));
        assertEquals("synced", jdbc.queryForObject("SELECT sync_status FROM erp_kingdee_warehouse_sync_record WHERE tenant_id=3", String.class));
        jdbc.update("UPDATE erp_kingdee_warehouse_sync_record SET deleted=1 WHERE tenant_id=3");
        assertNull(jdbc.queryForObject("SELECT active_source_flag FROM erp_kingdee_warehouse_sync_record WHERE tenant_id=3", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT active_source_flag FROM erp_kingdee_warehouse_sync_record WHERE tenant_id=2", Integer.class));
        assertEquals(100L, jdbc.queryForObject("SELECT active_warehouse_id FROM erp_kingdee_warehouse_sync_record WHERE tenant_id=2", Long.class));
    }

    @Test void missingLocalDependencyRollsBackPreviouslyInsertedTablesAndReleasesLocks() {
        seedSales();
        jdbc.update("UPDATE erp_sale_order_items SET product_id=999 WHERE tenant_id=2");
        assertTrue(assertThrows(IllegalStateException.class, () -> service.copy(2, 3)).getMessage().contains("关联不完整"));
        for (var table : ErpTenantCopyCatalog.tables()) assertEquals(0L, count(table.table(), 3));
        verify(sourceLock).unlock(); verify(targetLock).unlock();
    }

    @Test void regularTenantAdminCannotChooseOtherTenantIds() {
        login(2L);
        assertThrows(org.springframework.security.access.AccessDeniedException.class, () -> service.preview(2, 3));
        assertThrows(org.springframework.security.access.AccessDeniedException.class, () -> service.copy(2, 3));
        verifyNoInteractions(locks);
    }

    @Test void sameTenantAndEmptySourceFailWithoutWrites() {
        assertThrows(IllegalStateException.class, () -> service.copy(2, 2));
        assertTrue(assertThrows(IllegalStateException.class, () -> service.copy(2, 3)).getMessage().contains("没有可复制"));
    }

    @Test void failedSecondLockReleasesFirstAndDoesNotWrite() {
        seedSales();
        when(locks.acquire()).thenAnswer(call -> {
            if (TenantContextHolder.getRequiredTenantId() == 3L) throw new IllegalStateException("同步正在执行");
            return sourceLock;
        });
        assertThrows(RuntimeException.class, () -> service.copy(2, 3));
        verify(sourceLock).unlock();
        assertEquals(0L, count("erp_product", 3));
        assertEquals(1L, TenantContextHolder.getTenantId());
    }

    @Test void unknownLocalForeignKeyCannotSilentlyRetainAnotherTenantsIdentity() {
        seedSales();
        jdbc.execute("ALTER TABLE erp_product ADD COLUMN unexpected_id bigint");
        jdbc.update("UPDATE erp_product SET unexpected_id=999 WHERE tenant_id=2");
        assertTrue(assertThrows(IllegalStateException.class, () -> service.copy(2, 3)).getMessage().contains("未定义复制规则"));
        assertEquals(0L, count("erp_product_unit", 3));
    }

    @Test void batchGeneratedIdentitiesStayCorrectAcrossMultiplePages() {
        List<Object[]> units = new ArrayList<>();
        for (int i = 1; i <= 1203; i++) units.add(new Object[]{i, 2, "unit-" + i});
        jdbc.batchUpdate("INSERT INTO erp_product_unit(id,tenant_id,name) VALUES(?,?,?)", units);
        jdbc.update("INSERT INTO erp_product(id,tenant_id,name,unit_id) VALUES"+
                "(2000,2,'unit-1203',1203),(2001,2,'unit-1',1),(2002,2,'unit-500',500),"+
                "(2003,2,'unit-501',501),(2004,2,'unit-1000',1000),(2005,2,'unit-1001',1001)");
        service.copy(2, 3);
        assertEquals(1203L, count("erp_product_unit", 3));
        assertEquals(6L, jdbc.queryForObject("SELECT COUNT(*) FROM erp_product p JOIN erp_product_unit u "+
                "ON u.id=p.unit_id AND u.tenant_id=p.tenant_id AND u.name=p.name WHERE p.tenant_id=3", Long.class));
        // Three unit pages and one product page; not one database round trip per row.
        verify(jdbc, times(4)).update(any(org.springframework.jdbc.core.PreparedStatementCreator.class),
                any(org.springframework.jdbc.support.KeyHolder.class));
    }

    @Test void filteredOrderMembershipIsSelectedOnceAcrossPagesAndExcludesNativeDeletedAndOtherTenantRows() {
        seedSales();
        List<Object[]> items = new ArrayList<>();
        for (int i = 0; i < 1203; i++) items.add(new Object[]{1000 + i, 2, 50, 40, 10, "entry-" + i});
        jdbc.batchUpdate("INSERT INTO erp_sale_order_items(id,tenant_id,order_id,product_id,product_unit_id,source_entry_id) VALUES(?,?,?,?,?,?)", items);
        jdbc.update("INSERT INTO erp_sale_order(id,tenant_id,customer_id) VALUES(3000,2,30),(3001,2,30)");
        jdbc.update("INSERT INTO erp_kingdee_sale_order_sync_record(tenant_id,sale_order_id,deleted) VALUES(2,3001,1)");
        jdbc.update("INSERT INTO erp_sale_order_items(id,tenant_id,order_id,product_id,product_unit_id,deleted)"
            + " VALUES(4000,2,3000,40,10,0),(4001,2,3001,40,10,0),(4002,2,50,40,10,1),(4003,4,50,40,10,0)");

        long previewCount = service.preview(2, 3).tables().stream()
            .filter(table -> table.table().equals("erp_sale_order_items")).findFirst().orElseThrow().count();
        assertEquals(1204L, previewCount);
        assertTrue(service.copy(2, 3).copied());
        assertEquals(previewCount, count("erp_sale_order_items", 3));
        assertEquals(1L, count("erp_sale_order", 3));
        assertEquals(id("erp_sale_order", 3), jdbc.queryForObject(
            "SELECT order_id FROM erp_sale_order_items WHERE tenant_id=3 AND source_entry_id='entry-1202'", Long.class));
        assertEquals(id("erp_product", 3), jdbc.queryForObject(
            "SELECT product_id FROM erp_sale_order_items WHERE tenant_id=3 AND source_entry_id='entry-1202'", Long.class));
        verify(jdbc, times(1)).queryForList(startsWith("SELECT s.id FROM erp_sale_order_items s"), eq(Long.class), eq(2L));
        verify(jdbc, never()).queryForList(contains("s.id>? AND EXISTS"), any(Object[].class));
    }

    @Test void doesNotCopyNativeOrdersAndPreservesProductionMaterialDependencies() {
        jdbc.update("INSERT INTO erp_sale_order(id,tenant_id,name) VALUES(100,2,'native')");
        jdbc.update("INSERT INTO mes_md_item(id,tenant_id,product_master_id) VALUES(101,2,12345)");
        jdbc.update("INSERT INTO mes_pro_work_order(id,tenant_id,product_id,status,quantity_produced,release_decision_id) VALUES(102,2,101,2,50,444)");
        jdbc.update("INSERT INTO mes_kingdee_production_order_sync_record(id,tenant_id,source_fid,work_order_id) VALUES(103,2,'P001',102)");
        jdbc.update("INSERT INTO mes_pro_work_order_bom(id,tenant_id,work_order_id,item_id) VALUES(104,2,102,101)");
        jdbc.update("INSERT INTO mes_kingdee_production_material_list(tenant_id,work_order_id,work_order_bom_id,product_id,child_material_id) VALUES(2,102,104,101,101)");
        service.copy(2, 3);
        assertEquals(0L, count("erp_sale_order", 3));
        assertEquals(id("mes_pro_work_order_bom", 3), jdbc.queryForObject("SELECT work_order_bom_id FROM mes_kingdee_production_material_list WHERE tenant_id=3", Long.class));
        assertNull(jdbc.queryForObject("SELECT product_master_id FROM mes_md_item WHERE tenant_id=3", Long.class));
        assertNull(jdbc.queryForObject("SELECT release_decision_id FROM mes_pro_work_order WHERE tenant_id=3", Long.class));
        assertEquals(0L, jdbc.queryForObject("SELECT quantity_produced FROM mes_pro_work_order WHERE tenant_id=3", Long.class));
        assertEquals(1L, jdbc.queryForObject("SELECT status FROM mes_pro_work_order WHERE tenant_id=3", Long.class));
    }

    @Test void materialLinesFollowImportedOrdersButKeepUnboundSyncRows() {
        jdbc.update("INSERT INTO mes_pro_work_order(id,tenant_id) VALUES(102,2),(202,2)");
        jdbc.update("INSERT INTO mes_kingdee_production_order_sync_record(tenant_id,work_order_id,deleted) VALUES(2,102,0),(2,202,1),(4,202,0)");
        jdbc.update("INSERT INTO mes_pro_work_order_bom(id,tenant_id,work_order_id) VALUES(104,2,102),(204,2,202)");
        jdbc.update("INSERT INTO mes_kingdee_production_material_list(tenant_id,name,work_order_id,work_order_bom_id) VALUES"+
                "(2,'erp',102,104),(2,'local',202,204),(2,'unbound',null,null),(2,'zero',0,null)");
        assertEquals(3L,service.preview(2,3).tables().stream()
                .filter(t -> t.table().equals("mes_kingdee_production_material_list")).findFirst().orElseThrow().count());
        assertTrue(service.copy(2,3).copied());
        assertEquals(List.of("erp","unbound","zero"), jdbc.queryForList(
                "SELECT name FROM mes_kingdee_production_material_list WHERE tenant_id=3 ORDER BY name",String.class));
        assertEquals(1L,count("mes_pro_work_order",3));
        assertEquals(1L,count("mes_pro_work_order_bom",3));
        assertEquals(id("mes_pro_work_order",3),jdbc.queryForObject(
                "SELECT work_order_id FROM mes_kingdee_production_material_list WHERE tenant_id=3 AND name='erp'",Long.class));
    }

    @Test void materialWithMissingOrForeignOrderBlocksBeforeWrites() {
        jdbc.update("INSERT INTO mes_pro_work_order(id,tenant_id) VALUES(102,4)");
        jdbc.update("INSERT INTO mes_kingdee_production_material_list(tenant_id,work_order_id) VALUES(2,102)");
        assertThrows(cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException.class,() -> service.preview(2,3));
        assertEquals(0L,count("mes_kingdee_production_material_list",3));
    }

    @Test void selectiveCloneOnlyCopiesRequestedTablesAndChecksEmptyTableSchema() {
        var selected = TenantCloneScope.tables(TenantCloneScope.validate(List.of("MATERIALS")));
        var engine = new ErpTenantCopyEngine(jdbc,selected);
        engine.validateSchema();
        seedSales();
        var transaction = new org.springframework.transaction.support.TransactionTemplate(
                new DataSourceTransactionManager(jdbc.getDataSource()));
        transaction.executeWithoutResult(status -> assertEquals(engine.counts(2),engine.copy(2,3,"9")));
        assertEquals(1,count("erp_product",3));
        assertEquals(id("erp_product_unit",3),jdbc.queryForObject("SELECT unit_id FROM erp_product WHERE tenant_id=3",Long.class));
        assertEquals(0,count("erp_customer",3));
        assertEquals(0,count("erp_sale_order",3));
        jdbc.execute("ALTER TABLE mes_md_item ADD COLUMN new_owner_id BIGINT");
        assertThrows(IllegalStateException.class,engine::validateSchema);
    }

    private void seedSales() {
        jdbc.update("INSERT INTO erp_product_unit(id,tenant_id,name) VALUES(10,2,'unit')");
        jdbc.update("INSERT INTO erp_product_category(id,tenant_id,parent_id) VALUES(20,2,0)");
        jdbc.update("INSERT INTO erp_customer(id,tenant_id,name) VALUES(30,2,'customer')");
        jdbc.update("INSERT INTO erp_product(id,tenant_id,category_id,unit_id) VALUES(40,2,20,10)");
        jdbc.update("INSERT INTO erp_sale_order(id,tenant_id,customer_id,name) VALUES(50,2,30,'source-order')");
        jdbc.update("INSERT INTO erp_sale_order_items(id,tenant_id,order_id,product_id,product_unit_id,source_entry_id) VALUES(60,2,50,40,10,'E001')");
        jdbc.update("INSERT INTO erp_kingdee_sale_order_sync_record(id,tenant_id,source_fid,sale_order_id) VALUES(70,2,'F100',50)");
    }
    private long count(String table, long tenant) { return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE tenant_id=?", Long.class, tenant); }
    private long id(String table, long tenant) { return jdbc.queryForObject("SELECT id FROM " + table + " WHERE tenant_id=?", Long.class, tenant); }
    private static void login(long tenant) {
        var user = new LoginUser().setId(9L).setTenantId(tenant);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }
    private static ErpKingdeeProperties properties(String account) {
        var value = new ErpKingdeeProperties();
        value.setBaseUrl("https://erp.example.invalid"); value.setAcctId(account);
        value.setUsername("fixture"); value.setPassword("fixture"); value.setLcid(2052);
        return value;
    }
}
