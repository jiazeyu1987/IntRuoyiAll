package cn.iocoder.yudao.module.mes.service.pro.workorder.sync;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.erp.dal.mysql.sync.ErpKingdeeSyncRunMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.sync.ErpKingdeeSyncWatermarkMapper;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncRunStatusEnum;
import cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTypeEnum;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProductionMaterialList;
import cn.iocoder.yudao.module.erp.service.sync.runtime.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderBomDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.*;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.transaction.SpringManagedTransactionFactory;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Real MyBatis batch SQL and Spring physical transactions against an isolated H2 database. */
class MesKingdeeProductionMaterialListBatchWriterTest {
    private ErpKingdeeSyncCheckpointService checkpointService;
    private cn.iocoder.yudao.module.erp.dal.mysql.sync.ErpKingdeeSyncCheckpointMapper checkpointMapper;
    private ErpKingdeeSyncRunMapper runMapper;
    private ErpKingdeeSyncWatermarkMapper watermarkMapper;
    private JdbcTemplate jdbc;
    private GenericApplicationContext application;
    private DataSourceTransactionManager transactions;
    private MesKingdeeProductionMaterialListBatchWriter writer;
    private ErpKingdeeSyncRuntimeTransactionService runtime;
    private MesProWorkOrderMapper orders;
    private MesProWorkOrderBomMapper boms;
    private MesMdItemMapper items;
    private MesKingdeeProductionMaterialListMapper materials;

    @BeforeEach
    void setup() throws Exception {
        // Initialize the actual application parser-cache policy even when this test runs on its own.
        Class.forName("cn.iocoder.yudao.framework.mybatis.config.YudaoMybatisAutoConfiguration");
        TenantContextHolder.setTenantId(165L);
        var source = new DriverManagerDataSource("jdbc:h2:mem:pml_" + UUID.randomUUID() + ";MODE=MySQL", "sa", "");
        // Keep one anchor connection alive; closing the context destroys only this test database.
        application = new GenericApplicationContext();
        var anchor = source.getConnection();
        application.getDefaultListableBeanFactory().registerDisposableBean("anchor", anchor::close);
        application.registerBean(DataSource.class, () -> source);
        jdbc = new JdbcTemplate(source);
        loadSchema("20260613_mes_kingdee_production_material_list.sql");
        loadSchema("20261215_erp_mes_sync_source_create_time.sql", "ALTER TABLE `mes_kingdee_production_material_list`");
        loadSchema("20260612_erp_kingdee_sync_runtime.sql");
        // Column added by 20261128_erp_kingdee_sync_target_code.sql; its combined
        // MySQL ADD COLUMN / ADD INDEX syntax is not accepted by H2.
        jdbc.execute("ALTER TABLE erp_kingdee_sync_run ADD COLUMN target_code varchar(100)");
        loadSchema("20261129_erp_kingdee_sync_checkpoint.sql");

        var configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        configuration.setLogImpl(org.apache.ibatis.logging.nologging.NoLoggingImpl.class);
        var global = new GlobalConfig();
        global.setDbConfig(new GlobalConfig.DbConfig().setIdType(IdType.AUTO));
        global.setMetaObjectHandler(new cn.iocoder.yudao.framework.mybatis.core.handler.DefaultDBFieldHandler());
        var plugins = new MybatisPlusInterceptor();
        plugins.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantLineHandler() {
            @Override public Expression getTenantId() {
                return new LongValue(TenantContextHolder.getRequiredTenantId());
            }
        }));
        var bean = new MybatisSqlSessionFactoryBean();
        bean.setDataSource(source);
        bean.setConfiguration(configuration);
        bean.setGlobalConfig(global);
        bean.setTransactionFactory(new SpringManagedTransactionFactory());
        bean.setPlugins(plugins);
        SqlSessionFactory factory = Objects.requireNonNull(bean.getObject());
        factory.getConfiguration().addMapper(MesKingdeeProductionMaterialListMapper.class);
        factory.getConfiguration().addMapper(ErpKingdeeSyncRunMapper.class);
        factory.getConfiguration().addMapper(cn.iocoder.yudao.module.erp.dal.mysql.sync.ErpKingdeeSyncCheckpointMapper.class);
        factory.getConfiguration().addMapper(ErpKingdeeSyncWatermarkMapper.class);
        application.registerBean(SqlSessionFactory.class, () -> factory);
        application.refresh();
        var sessions = new SqlSessionTemplate(factory);
        materials = sessions.getMapper(MesKingdeeProductionMaterialListMapper.class);
        checkpointMapper = sessions.getMapper(cn.iocoder.yudao.module.erp.dal.mysql.sync.ErpKingdeeSyncCheckpointMapper.class);
        runMapper = sessions.getMapper(ErpKingdeeSyncRunMapper.class);
        transactions = new DataSourceTransactionManager(source);
        watermarkMapper = sessions.getMapper(ErpKingdeeSyncWatermarkMapper.class);
        var runtimeTarget = new ErpKingdeeSyncRuntimeTransactionService(watermarkMapper, runMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(runtimeTarget, "checkpointMapper", checkpointMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(runtimeTarget, "checkpointService",
                proxy(new ErpKingdeeSyncCheckpointService(checkpointMapper, runMapper)));
        runtime = proxy(runtimeTarget);
        orders = mock(MesProWorkOrderMapper.class);
        boms = mock(MesProWorkOrderBomMapper.class);
        items = mock(MesMdItemMapper.class);
        var target = new MesKingdeeProductionMaterialListBatchWriter(materials, orders, boms, items, runtime);
        checkpointService = mock(ErpKingdeeSyncCheckpointService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(target, "checkpointService", checkpointService);
        writer = proxy(target);
        jdbc.update("INSERT INTO erp_kingdee_sync_run (id,sync_type,trigger_type,status,started_at,tenant_id) VALUES (91,?,'FULL',?,CURRENT_TIMESTAMP,165)",
                ErpKingdeeSyncTypeEnum.PRODUCTION_MATERIAL_LIST.getType(), ErpKingdeeSyncRunStatusEnum.RUNNING.getStatus());
    }

    @AfterEach
    void close() {
        TenantContextHolder.clear();
        if (application != null) application.close();
    }

    @Test
    void realCheckpointCommitsWithPageAndRetainsCursorAfterFailedPageAcrossTenants() {
        var checkpoints = proxy(new ErpKingdeeSyncCheckpointService(checkpointMapper, runMapper));
        checkpoints.open(91L, "source-fingerprint", "FULL_UPDATE");
        var target = new MesKingdeeProductionMaterialListBatchWriter(materials, orders, boms, items, runtime);
        org.springframework.test.util.ReflectionTestUtils.setField(target, "checkpointService", checkpoints);
        var checkpointWriter = proxy(target);
        checkpointWriter.writePage(91L, List.of(row(1), row(2)));
        String committedCursor = cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeMaterialListCursor
                .of(row(2)).toJson();
        assertEquals(committedCursor, checkpoints.get(91L).getCursorJson());

        // Force a failure after the real cursor UPDATE, before the shared transaction commits.
        var failingCheckpointMapper = mock(
                cn.iocoder.yudao.module.erp.dal.mysql.sync.ErpKingdeeSyncCheckpointMapper.class,
                org.mockito.AdditionalAnswers.delegatesTo(checkpointMapper));
        doAnswer(call -> {
            checkpointMapper.updateById(call.getArgument(0,
                    cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncCheckpointDO.class));
            throw new IllegalStateException("interrupted after cursor update");
        }).when(failingCheckpointMapper).updateById(any(
                cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncCheckpointDO.class));
        var failingCheckpoints = proxy(new ErpKingdeeSyncCheckpointService(failingCheckpointMapper, runMapper));
        org.springframework.test.util.ReflectionTestUtils.setField(target, "checkpointService", failingCheckpoints);
        assertThrows(IllegalStateException.class, () -> checkpointWriter.writePage(91L, List.of(row(4))));
        assertEquals(committedCursor, checkpoints.get(91L).getCursorJson());
        assertEquals(2, count());
        assertEquals(2, progress("created_count"));
        assertEquals(2, count());
        assertEquals(2, progress("created_count"));

        var failedRuntime = mock(ErpKingdeeSyncRuntimeTransactionService.class);
        doThrow(new IllegalStateException("counter write failed")).when(failedRuntime)
                .recordProductionMaterialListProgress(eq(91L), any());
        var failedTarget = new MesKingdeeProductionMaterialListBatchWriter(materials, orders, boms, items, failedRuntime);
        org.springframework.test.util.ReflectionTestUtils.setField(failedTarget, "checkpointService", checkpoints);
        var failedWriter = proxy(failedTarget);
        assertThrows(IllegalStateException.class, () -> failedWriter.writePage(91L, List.of(row(3))));
        assertEquals(committedCursor, checkpoints.get(91L).getCursorJson());
        assertEquals(2, count());
        assertEquals(2, progress("created_count"));
        TenantUtils.execute(166L, () -> assertNull(checkpoints.get(91L)));
        assertEquals(committedCursor, checkpoints.get(91L).getCursorJson());
    }

    @Test
    void checkpointFailureRollsBackDataAndProgressTogether() {
        doThrow(new IllegalStateException("checkpoint storage failed")).when(checkpointService).advance(eq(91L), any());
        assertThrows(IllegalStateException.class, () -> writer.writePage(91L, List.of(row(1))));
        assertEquals(0, count());
        assertEquals(0, progress("created_count"));
    }

    @Test
    void missingCheckpointNeverCommitsAnUnresumablePage() {
        var checkpoints = proxy(new ErpKingdeeSyncCheckpointService(checkpointMapper, runMapper));
        var target = new MesKingdeeProductionMaterialListBatchWriter(materials, orders, boms, items, runtime);
        org.springframework.test.util.ReflectionTestUtils.setField(target, "checkpointService", checkpoints);
        assertThrows(IllegalStateException.class, () -> proxy(target).writePage(91L, List.of(row(1))));
        assertEquals(0, count());
        assertEquals(0, progress("created_count"));
        assertNull(checkpoints.get(91L));
    }

    @Test
    void writesThousandRowsThenRerunSkipsWithoutDuplicatesOrPerRowLookups() {
        List<ErpKingdeeProductionMaterialList> page = IntStream.range(0, 1000).mapToObj(this::row).toList();
        assertEquals(1000, writer.writePage(91L, page).getCreatedCount());
        assertEquals(1000, writer.writePage(91L, page).getSkippedCount());
        assertEquals(1000, count());
        assertEquals(1000, progress("created_count"));
        assertEquals(1000, progress("skipped_count"));
        verify(orders, times(2)).selectListByCodes(any());
        verify(items).selectListByCodes(any());
        verify(items, never()).selectByCode(any());
        verify(orders, never()).selectByIdForUpdate(any());
    }

    @Test
    void laterBatchFailureRollsBackItsFlushedRowsButRetainsEarlierPageAndProgress() {
        writer.writePage(91L, List.of(row(1)));
        var invalidPage = new ArrayList<>(IntStream.range(2, 205).mapToObj(this::row).toList());
        invalidPage.add(ErpKingdeeProductionMaterialList.builder().formId("PRD_PPBOM").billNo("invalid")
                .productCode("P").productionOrderNo("MO").productionOrderLineNo(1).childMaterialCode("C")
                .requiredQuantity(BigDecimal.ONE).build()); // required child name missing, after first JDBC flush
        assertThrows(RuntimeException.class, () -> writer.writePage(91L, invalidPage));
        assertEquals(1, count());
        assertEquals(1, progress("created_count"));
        runtime.fail(new ErpKingdeeSyncExecution(91L, ErpKingdeeSyncContext.builder()
                .windowEnd(LocalDateTime.now()).build()), new IllegalStateException("page failed"));
        assertEquals(1, progress("created_count"));
        assertEquals(ErpKingdeeSyncRunStatusEnum.FAILED.getStatus(), progress("status"));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM erp_kingdee_sync_watermark", Integer.class));
    }

    @Test
    void localBillConflictsEvenWhenTheIncomingLineUsesAnotherMaterial() {
        writer.writePage(91L, List.of(row(1)));
        jdbc.update("UPDATE mes_kingdee_production_material_list SET source_form_id='LOCAL_MANUAL' WHERE tenant_id=165");
        var anotherLine = row(1);
        anotherLine.setChildMaterialCode("OTHER");
        assertThrows(IllegalArgumentException.class, () -> writer.writeRefreshPage(91L, List.of(anotherLine)));
        assertEquals(1, materials.selectBillForEdit(165L, "B1", false).size());
        TenantUtils.execute(166L, () -> assertTrue(materials.localSourceBills(List.of("B1")).isEmpty()));
    }

    @Test
    void refreshCountsDeletedBillsAsSkippedAndStillImportsOtherBills() {
        assertEquals(1, writer.writePage(91L, List.of(row(1))).getCreatedCount());
        assertEquals(1, materials.softDeleteBill(165L, "B1"));
        var anotherLine = row(1);
        anotherLine.setChildMaterialCode("OTHER");
        var result = writer.writeRefreshPage(91L, List.of(row(1), anotherLine, row(2)));
        assertEquals(2, result.getSkippedCount());
        assertEquals(1, result.getCreatedCount());
        assertEquals(2, progress("skipped_count"));
        assertTrue(materials.selectBillForEdit(165L, "B1", false).isEmpty());
        assertEquals(1, materials.selectBillForEdit(165L, "B2", false).size());
        assertEquals(1, writer.writePage(91L, List.of(row(1))).getSkippedCount());
        TenantUtils.execute(166L, () -> assertTrue(materials.deletedSourceBills(List.of("B1")).isEmpty()));
    }

    @Test
    void refreshUpdatesExistingQuantitiesAndOnlyQueriesRequestingTenant() {
        var source = row(1);
        assertEquals(1, writer.writePage(91L, List.of(source)).getCreatedCount());
        source.setRequiredQuantity(new BigDecimal("7"));
        source.setChildMaterialName("corrected child");
        when(orders.selectListByCodes(any())).thenAnswer(call -> {
            assertEquals(165L, TenantContextHolder.getRequiredTenantId());
            assertFalse(cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.isIgnore());
            return List.of();
        });

        assertEquals(1, writer.writeRefreshPage(91L, List.of(source)).getUpdatedCount());

        var saved = materials.selectBySourceLine("B1", "MO", 1, "C");
        assertEquals(0, new BigDecimal("7").compareTo(saved.getRequiredQuantity()));
        assertEquals("corrected child", saved.getChildMaterialName());
        assertEquals(1, count());
        assertEquals(1, progress("updated_count"));
    }

    @Test
    void refreshRejectsOtherTenantWorkOrdersBeforeWriting() {
        when(orders.selectListByCodes(any())).thenReturn(List.of(order(501L, 1L, 20L)));
        assertThrows(IllegalStateException.class, () -> writer.writeRefreshPage(91L, List.of(row(1))));
        assertEquals(0, count());
        assertEquals(0, progress("created_count"));
    }

    @Test
    void missingOrOtherTenantProgressRecordRollsBackBusinessRows() {
        assertThrows(IllegalStateException.class, () -> writer.writePage(999L, List.of(row(1))));
        assertEquals(0, count());
        TenantUtils.execute(1L, () -> assertThrows(IllegalStateException.class,
                () -> writer.writePage(91L, List.of(row(1)))));
        assertEquals(0, count());
        assertEquals(0, progress("created_count"));
    }

    @Test
    void pageCommitsIndependentlyOfAnyCallerTransaction() {
        assertThrows(IllegalStateException.class, () -> new TransactionTemplate(transactions).executeWithoutResult(status -> {
            writer.writePage(91L, List.of(row(1)));
            throw new IllegalStateException("caller failed after commit");
        }));
        assertEquals(1, count());
        assertEquals(1, progress("created_count"));
    }

    @Test
    void duplicateRowsWithinPageAreInsertedOnceAndExistingColumnsAreBackfilled() {
        var source = row(1);
        assertEquals(1, writer.writePage(91L, List.of(source, source)).getCreatedCount());
        jdbc.update("UPDATE mes_kingdee_production_material_list SET drawing_number=NULL,demand_time=NULL");
        assertEquals(1, writer.writePage(91L, List.of(source)).getUpdatedCount());
        var saved = materials.selectBySourceLine("B1", "MO", 1, "C");
        assertEquals("drawing", saved.getDrawingNumber());
        assertEquals(source.getDemandTime(), saved.getDemandTime());
        assertEquals(1, count());
        assertEquals(1, progress("updated_count"));
    }

    @Test
    void skipExistingRejectsCrossTenantOrdersWithoutWritingOrProgress() {
        when(orders.selectListByCodes(any())).thenAnswer(call -> {
            assertFalse(TenantContextHolder.isIgnore());
            assertEquals(165L, TenantContextHolder.getRequiredTenantId());
            return List.of(order(501L, 1L, 20L));
        });
        assertThrows(IllegalStateException.class, () -> writer.writePage(91L, List.of(row(1))));
        assertEquals(0, count());
        assertEquals(0, progress("created_count"));
        assertEquals(165L, TenantContextHolder.getRequiredTenantId());
    }
    @Test
    void changedWorkOrderAbortsWholePage() {
        when(orders.selectListByCodes(any())).thenReturn(List.of(order(501L, 1L, 20L)));
        assertThrows(IllegalStateException.class, () -> writer.writePage(91L, List.of(row(1))));
        assertEquals(165L, TenantContextHolder.getTenantId());
        assertEquals(0, count());
        assertEquals(0, progress("created_count"));
    }

    @Test
    void progressCannotBeCommittedOutsidePageTransaction() {
        assertThrows(org.springframework.transaction.IllegalTransactionStateException.class, () ->
                runtime.recordProductionMaterialListProgress(91L, ErpKingdeeSyncRunResult.success(null, 1, 0, 0, 0)));
        assertEquals(0, progress("created_count"));
    }

    private int count() { return jdbc.queryForObject("SELECT COUNT(*) FROM mes_kingdee_production_material_list", Integer.class); }
    private int progress(String column) { return jdbc.queryForObject("SELECT " + column + " FROM erp_kingdee_sync_run WHERE id=91", Integer.class); }
    @SuppressWarnings("unchecked")
    private <T> T proxy(T target) {
        var factory = new ProxyFactory(target);
        factory.setProxyTargetClass(true);
        factory.addAdvice(new TransactionInterceptor(transactions, new AnnotationTransactionAttributeSource()));
        return (T) factory.getProxy();
    }
    private void loadSchema(String name) throws Exception {
        loadSchema(name, "");
    }

    private void loadSchema(String name, String prefix) throws Exception {
        Path root = Path.of("").toAbsolutePath();
        while (root != null && !Files.exists(root.resolve("IntRuoyiBackend/sql/mysql").resolve(name))) root = root.getParent();
        assertNotNull(root, "repository SQL migration must be available");
        String sql = Files.readString(root.resolve("IntRuoyiBackend/sql/mysql").resolve(name))
                .replaceAll("(?m)^--.*", "")
                .replaceAll("(?i)CHARACTER SET(?:\\s*=)?\\s*utf8mb4", "")
                .replaceAll("(?i)COLLATE(?:\\s*=)?\\s*utf8mb4_unicode_ci", "")
                .replaceAll("(?i)USING BTREE", "")
                .replace("b'0'", "0")
                .replaceAll("(?i)ENGINE\\s*=\\s*InnoDB", "")
                .replaceAll("(?i)DEFAULT CHARSET=utf8mb4", "");
        var statements = java.util.Arrays.stream(sql.split(";")).map(String::trim)
                .filter(statement -> !statement.isEmpty() && statement.startsWith(prefix)).toList();
        assertFalse(statements.isEmpty(), name);
        for (String statement : statements) jdbc.execute(statement);
    }
    private MesProWorkOrderDO order(Long id, Long tenant, Long product) {
        var result = new MesProWorkOrderDO().setId(id).setCode("MO").setProductId(product);
        result.setTenantId(tenant);
        return result;
    }
    private ErpKingdeeProductionMaterialList row(int id) {
        return ErpKingdeeProductionMaterialList.builder().formId("PRD_PPBOM").billNo("B" + id)
                .entryId(String.valueOf(id)).productCode("P").productionOrderNo("MO").productionOrderLineNo(1)
                .childMaterialCode("C").childMaterialName("child").requiredQuantity(BigDecimal.ONE)
                .drawingNumber("drawing").demandTime(LocalDateTime.of(2026, 10, 29, 0, 0)).rawPayload("[]").build();
    }
    @Test
    void recentFullSync_skipsExistingRowsWithoutBackfillingColumns() {
        var source = row(1);
        assertEquals(1, writer.writePage(91L, List.of(source)).getCreatedCount());
        jdbc.update("UPDATE mes_kingdee_production_material_list SET drawing_number=NULL,demand_time=NULL");
        var result = writer.writePage(91L, List.of(source), true);
        assertEquals(1, result.getSkippedCount());
        assertEquals(0, result.getUpdatedCount());
        var saved = materials.selectBySourceLine("B1", "MO", 1, "C");
        assertNull(saved.getDrawingNumber());
        assertNull(saved.getDemandTime());
        assertEquals(0, progress("updated_count"));
    }


    @Test void automaticPageSurvivesInterruptionAndOnlyTheFinishedWindowMovesTheWatermark() {
        var end = LocalDateTime.of(2026, 12, 27, 8, 0);
        var type = ErpKingdeeSyncTypeEnum.PRODUCTION_MATERIAL_LIST;
        var run = runMapper.selectById(91L);
        run.setTriggerType("AUTO");
        run.setWindowStartTime(LocalDateTime.of(1970, 1, 1, 0, 0));
        run.setWindowEndTime(end);
        assertEquals(1, runMapper.updateById(run));
        var checkpoints = proxy(new ErpKingdeeSyncCheckpointService(checkpointMapper, runMapper));
        checkpoints.open(91L, "source", "AUTO_UPDATE");
        var target = new MesKingdeeProductionMaterialListBatchWriter(materials, orders, boms, items, runtime);
        org.springframework.test.util.ReflectionTestUtils.setField(target, "checkpointService", checkpoints);
        var pages = proxy(target);
        pages.writeRefreshPage(91L, List.of(row(1), row(2)));
        String cursor = checkpoints.get(91L).getCursorJson();
        assertNotNull(cursor);
        runtime.recoverInterruptedAfterLock(type.getType());
        assertEquals(30, runMapper.selectById(91L).getStatus());
        assertThrows(IllegalStateException.class, () -> pages.writeRefreshPage(91L, List.of(row(3))));
        assertEquals(2, count());
        assertEquals(cursor, checkpoints.get(91L).getCursorJson());
        assertNull(watermarkMapper.selectBySyncType(type.getType()));

        var next = ErpKingdeeSyncCommand.builder().syncType(type).windowEnd(end.plusDays(1))
                .triggerType(cn.iocoder.yudao.module.erp.enums.sync.ErpKingdeeSyncTriggerTypeEnum.AUTO)
                .pageTransactions(true).build();
        var resumed = runtime.start(next);
        assertEquals(91L, resumed.getRunId());
        assertEquals(end, resumed.getContext().getWindowEnd());
        assertEquals(cursor, checkpoints.open(91L, "source", "AUTO_UPDATE").getCursorJson());
        assertEquals(1, checkpoints.get(91L).getResumeCount());
        assertThrows(IllegalStateException.class, () -> runtime.complete(resumed,
                ErpKingdeeSyncRunResult.success(end, 0, 0, 0, 0)));
        assertNull(watermarkMapper.selectBySyncType(type.getType()));
        assertEquals(10, runMapper.selectById(91L).getStatus());
        pages.writeRefreshPage(91L, List.of(row(3)));
        assertEquals(3, count());
        assertNull(watermarkMapper.selectBySyncType(type.getType()));
        checkpoints.finish(91L);
        runtime.complete(resumed, ErpKingdeeSyncRunResult.success(end, 1, 0, 0, 0));
        assertEquals(3, progress("created_count"));
        assertEquals(20, runMapper.selectById(91L).getStatus());
        assertEquals(end, watermarkMapper.selectBySyncType(type.getType()).getLastSuccessTime());
    }
}
