package cn.iocoder.yudao.module.erp.service.stock.sync;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.*;
import cn.iocoder.yudao.module.erp.dal.mysql.product.*;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeInventoryRow;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import cn.hutool.extra.spring.SpringUtil;
import com.baomidou.mybatisplus.extension.spi.SpringCompatibleSet;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericApplicationContext;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ErpKingdeeStockProductPersistenceTest {
    private final Long previousTenant = TenantContextHolder.getTenantId();
    private final GenericApplicationContext beans = new GenericApplicationContext();
    private final Object previousContext = ReflectionTestUtils.getField(SpringUtil.class, "applicationContext");
    private final Object previousBeanFactory = ReflectionTestUtils.getField(SpringUtil.class, "beanFactory");
    private final org.springframework.context.ApplicationContext previousMybatisContext = SpringCompatibleSet.applicationContext;

    @AfterEach
    void restoreSpringContext() {
        TenantContextHolder.setTenantId(previousTenant);
        SpringCompatibleSet.applicationContext = previousMybatisContext;
        ReflectionTestUtils.setField(SpringUtil.class, "applicationContext", previousContext);
        ReflectionTestUtils.setField(SpringUtil.class, "beanFactory", previousBeanFactory);
        beans.close();
    }

    @Test void missingProductVisibleInSameSessionExistingNotDuplicatedAndFailureRollsBack() throws Exception {
        TenantContextHolder.setTenantId(165L);
        var ds = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        beans.getBeanFactory().registerSingleton("dataSource", ds);
        beans.refresh();
        var spring = new SpringUtil();
        spring.postProcessBeanFactory(beans.getBeanFactory());
        spring.setApplicationContext(beans);
        var jdbc = new JdbcTemplate(ds);
        jdbc.execute("CREATE TABLE erp_product(id bigint PRIMARY KEY, name varchar(100),bar_code varchar(100),manual_created boolean DEFAULT FALSE,category_id bigint,unit_id bigint,status int,standard varchar(100),remark varchar(100),expiry_day int,weight decimal,purchase_price decimal,sale_price decimal,min_price decimal,source_create_time timestamp,creator varchar(64),updater varchar(64),create_time timestamp,update_time timestamp,deleted int DEFAULT 0,tenant_id bigint DEFAULT 165)");
        var config = new MybatisConfiguration(); config.addMapper(ErpProductMapper.class); config.addMapper(cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMapper.class);
        var bean = new MybatisSqlSessionFactoryBean(); bean.setDataSource(ds); bean.setConfiguration(config);
        // Db.saveBatch resolves the session factory through the shared MyBatis-Plus context.
        bean.setApplicationContext(beans);
        var factory = bean.getObject();
        beans.getBeanFactory().registerSingleton("sqlSessionFactory", factory);
        var session = new SqlSessionTemplate(factory);
        var service = new ErpKingdeeStockSyncServiceImpl(null, null, null, null, null, null, null, null);
        ReflectionTestUtils.setField(service, "productMapper", session.getMapper(ErpProductMapper.class));
        var category = mock(ErpProductCategoryMapper.class);
        when(category.selectByCode("KINGDEE_STOCK_PRODUCT")).thenReturn(new ErpProductCategoryDO().setId(1L));
        ReflectionTestUtils.setField(service, "productCategoryMapper", category);
        var unit = mock(ErpProductUnitMapper.class);
        when(unit.selectByName("PCS")).thenReturn(new ErpProductUnitDO().setId(2L));
        ReflectionTestUtils.setField(service, "productUnitMapper", unit);
        var row = new ErpKingdeeInventoryRow(); row.setMaterialNumber("TEST"); row.setMaterialName("Test"); row.setUnitName("PCS");
        jdbc.execute("CREATE TABLE erp_stock_record(tenant_id bigint, deleted int, biz_type int, biz_id bigint, biz_item_id bigint)");
        jdbc.execute("CREATE TABLE erp_stock(id bigint PRIMARY KEY,product_id bigint,warehouse_id bigint,count decimal CHECK(count >= 0),creator varchar(64),updater varchar(64),create_time timestamp,update_time timestamp,deleted int DEFAULT 0,tenant_id bigint DEFAULT 165)");
        ReflectionTestUtils.setField(service, "stockMapper", session.getMapper(cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMapper.class));
        var warehouse = mock(cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpKingdeeWarehouseSyncRecordMapper.class);
        when(warehouse.selectBySourceKey("ORG", "WH")).thenReturn(new cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpKingdeeWarehouseSyncRecordDO().setWarehouseId(10L));
        ReflectionTestUtils.setField(service, "warehouseSyncRecordMapper", warehouse);
        var props = mock(cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProperties.class);
        var configService = mock(cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService.class);
        when(configService.getEffectiveProperties()).thenReturn(props);
        ReflectionTestUtils.setField(service, "kingdeeConfigService", configService);
        var client = mock(cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeInventoryClient.class);
        ReflectionTestUtils.setField(service, "inventoryClient", client);
        row.setStockOrgNumber("ORG"); row.setWarehouseNumber("WH"); row.setQuantity(java.math.BigDecimal.ONE);
        var start = java.time.LocalDateTime.of(2026,1,1,0,0); var end = start.plusDays(1);
        when(client.fetchChangedInventorySnapshot(props,start,end)).thenReturn(List.of(row));
        var executor = new cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor();
        ReflectionTestUtils.setField(executor,"transactionManager",new DataSourceTransactionManager(ds));
        ReflectionTestUtils.setField(service,"itemExecutor",executor);
        assertEquals(1,service.syncStockSnapshot(service.readChangedSnapshot(start,end)).getSyncedCount());
        assertEquals(1,service.syncStockSnapshot(service.readChangedSnapshot(start,end)).getSyncedCount());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM erp_product",Integer.class));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM erp_stock",Integer.class));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM erp_stock s JOIN erp_product p ON p.id=s.product_id WHERE p.bar_code='TEST' AND s.count=1",Integer.class));
        jdbc.update("UPDATE erp_stock SET deleted=1");
        var skipped = service.syncStockSnapshot(service.readChangedSnapshot(start, end));
        assertEquals(1, skipped.getSkippedCount());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM erp_stock WHERE deleted=0", Integer.class));
        jdbc.update("INSERT INTO erp_stock_record VALUES (165,0,90,7,7),(166,0,90,8,8),(165,0,91,9,9)");
        var stocks = session.getMapper(cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockMapper.class);
        assertEquals(Set.of(7L), stocks.manualStockIds(null));
        assertEquals(Set.of(7L), stocks.manualStockIds(7L));
        assertFalse(stocks.hasDeletedStock(22L, 10L));
        jdbc.update("UPDATE erp_product SET deleted=1");
        var products = session.getMapper(ErpProductMapper.class);
        assertTrue(products.hasDeletedBarCode("TEST"));
        cn.iocoder.yudao.framework.tenant.core.util.TenantUtils.execute(166L,
                () -> assertFalse(products.hasDeletedBarCode("TEST")));
        row.setMaterialNumber("FAIL"); row.setQuantity(java.math.BigDecimal.valueOf(-1));
        var failure = assertThrows(RuntimeException.class, () -> service.syncStockSnapshot(service.readChangedSnapshot(start,end)));
        Throwable cause = failure; boolean constraintFailed = false;
        while (cause != null) { if (cause instanceof java.sql.SQLException sql && "23513".equals(sql.getSQLState())) constraintFailed = true; cause = cause.getCause(); }
        assertTrue(constraintFailed, failure.toString());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM erp_product",Integer.class));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM erp_stock",Integer.class));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM erp_product WHERE bar_code='FAIL'",Integer.class));
    }
}
