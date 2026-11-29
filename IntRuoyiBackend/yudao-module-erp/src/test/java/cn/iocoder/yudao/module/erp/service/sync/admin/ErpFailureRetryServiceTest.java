package cn.iocoder.yudao.module.erp.service.sync.admin;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.erp.service.config.*;
import cn.iocoder.yudao.module.erp.service.product.sync.ErpKingdeeProductSyncService;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCancellation;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class ErpFailureRetryServiceTest {
    private JdbcTemplate db;
    private ErpFailureRetryService service;
    private final ErpKingdeeProductSyncService products=mock(ErpKingdeeProductSyncService.class);
    private final SecurityFrameworkService security=mock(SecurityFrameworkService.class);
    private final ErpKingdeeSourceFingerprint fingerprint=mock(ErpKingdeeSourceFingerprint.class);
    private final ErpKingdeeSyncCancellation locks=mock(ErpKingdeeSyncCancellation.class);
    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(1L);
        db=new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:"+java.util.UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1","sa",""));
        db.execute("CREATE TABLE erp_kingdee_sync_run(id bigint, tenant_id bigint, sync_type varchar, status int, ended_at timestamp, deleted int)");
        db.execute("CREATE TABLE erp_kingdee_sync_failure(id bigint, tenant_id bigint, run_id bigint, sync_type varchar, source_id varchar,source_code varchar,stage varchar,source_fingerprint varchar,deleted int)");
        db.execute("CREATE TABLE erp_kingdee_failure_retry(id bigint AUTO_INCREMENT PRIMARY KEY,tenant_id bigint,run_id bigint,failure_id bigint,status varchar,reason varchar)");
        db.update("INSERT INTO erp_kingdee_sync_run VALUES(7,1,'PRODUCT',30,CURRENT_TIMESTAMP,0)");
        db.update("INSERT INTO erp_kingdee_sync_failure VALUES(9,1,7,'PRODUCT','P','P','PRODUCT','origin',0)");
        when(security.hasPermission("erp:data-product:operate")).thenReturn(true);
        when(fingerprint.current()).thenReturn("origin");
        service=new ErpFailureRetryService(db,security,products,null,null,null,null,mock(ErpKingdeeSourceLock.class),fingerprint,locks);
    }
    @AfterEach void clearTenant() { TenantContextHolder.clear(); }
    @Test void refusesWrongTenantRunPermissionAndSourceBeforeWriting() {
        TenantContextHolder.setTenantId(2L);
        assertThrows(RuntimeException.class,()->service.retry(7,9));
        TenantContextHolder.setTenantId(1L);
        assertThrows(RuntimeException.class,()->service.retry(8,9));
        when(security.hasPermission("erp:data-product:operate")).thenReturn(false);
        assertThrows(org.springframework.security.access.AccessDeniedException.class,()->service.retry(7,9));
        when(security.hasPermission("erp:data-product:operate")).thenReturn(true);
        when(fingerprint.current()).thenReturn("different");
        assertThrows(RuntimeException.class,()->service.retry(7,9));
        db.update("UPDATE erp_kingdee_sync_failure SET source_fingerprint=NULL");
        assertThrows(RuntimeException.class,()->service.retry(7,9));
        db.update("UPDATE erp_kingdee_sync_run SET status=10,ended_at=NULL");
        assertThrows(RuntimeException.class,()->service.retry(7,9));
        verifyNoInteractions(products,locks);
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM erp_kingdee_failure_retry",Integer.class));
    }
    @Test void retainsOriginalAndIndependentAttemptsAndNeverReplaysSuccess() {
        doAnswer(invocation->{
            // Separate connection observes the pending attempt before any business transaction.
            assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM erp_kingdee_failure_retry WHERE status='RUNNING'",Integer.class));
            throw new IllegalStateException("source payload with secret");
        }).doNothing().when(products).retrySingleMaterial("P");
        var first=service.retry(7,9);
        assertEquals("FAILED",first.status());
        assertFalse(first.reason().contains("secret"));
        assertEquals("SUCCESS",service.retry(7,9).status());
        assertThrows(RuntimeException.class,()->service.retry(7,9));
        verify(products,times(2)).retrySingleMaterial("P");
        verify(locks,times(3)).unlock("PRODUCT");
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM erp_kingdee_failure_retry",Integer.class));
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM erp_kingdee_sync_failure WHERE id=9",Integer.class));
    }
    @Test void refusesUnknownPreviousOutcome() {
        db.update("INSERT INTO erp_kingdee_failure_retry(tenant_id,run_id,failure_id,status) VALUES(1,7,9,'RUNNING')");
        assertThrows(RuntimeException.class,()->service.retry(7,9));
        verifyNoInteractions(products);
    }
    @Test void requiresExactIdentityAndMaterialStage() {
        assertNull(check("PURCHASE_ORDER","123",null,"读取源单"));
        assertNull(check("SALE_ORDER","123","X","构建并新增订单"));
        assertNotNull(check("SALE_ORDER","","123","读取源单"));
        assertNotNull(check("PURCHASE_ORDER","1 or 1=1","PO","读取源单"));
        assertNull(check("PRODUCTION_PICK_LIST","1","PK-1","SAVE"));
        assertNotNull(check("PRODUCTION_REPLENISHMENT_LIST","1","","READ"));
        assertNull(check("PRODUCT","A","A","MATERIAL_READ"));
        assertNull(check("PRODUCT","A","A","PRODUCT"));
        assertNotNull(check("PRODUCT","","","PRODUCT"));
        assertNotNull(check("PRODUCT"," A"," A","PRODUCT"));
        assertNotNull(check("PRODUCT","A","B","PRODUCT"));
        assertNotNull(check("PRODUCT","A","A","INVENTORY"));
        assertNotNull(check("STOCK","A","A","PRODUCT"));
    }
    String check(String type,String id,String code,String stage) {
        return ErpFailureRetryService.rejection(new ErpFailureRetryService.Source(type,id,code,stage));
    }
}
