package cn.iocoder.yudao.module.mes.service.pro.workorder.sync;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionReplenishmentListMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.kingdee.ErpKingdeeInventoryListMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesKingdeeBomListMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DataSyncDeletionMapperTest {

    @Test
    void repeatedSyncKeepsDeletedKeysInTheirOwnTenantOnly() throws Exception {
        var dataSource = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL", "sa", "");
        try (var anchor = dataSource.getConnection()) {
            var jdbc = new JdbcTemplate(dataSource);
            var config = new MybatisConfiguration();
            config.addMapper(ErpKingdeeProductionPickListMapper.class);
            config.addMapper(ErpKingdeeProductionReplenishmentListMapper.class);
            config.addMapper(ErpKingdeeInventoryListMapper.class);
            config.addMapper(MesKingdeeBomListMapper.class);
            config.addMapper(MesProWorkOrderMapper.class);
            var interceptor = new MybatisPlusInterceptor();
            interceptor.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantLineHandler() {
                @Override public Expression getTenantId() {
                    return new LongValue(TenantContextHolder.getRequiredTenantId());
                }
            }));
            var bean = new MybatisSqlSessionFactoryBean();
            bean.setConfiguration(config);
            bean.setDataSource(dataSource);
            bean.setPlugins(interceptor);
            var session = new SqlSessionTemplate(bean.getObject());
            var picks = session.getMapper(ErpKingdeeProductionPickListMapper.class);
            var feeds = session.getMapper(ErpKingdeeProductionReplenishmentListMapper.class);
            var details = session.getMapper(ErpKingdeeInventoryListMapper.class);
            var boms = session.getMapper(MesKingdeeBomListMapper.class);
            var orders = session.getMapper(MesProWorkOrderMapper.class);

            for (var table : List.of("erp_kingdee_production_pick_list", "erp_kingdee_production_replenishment_list")) {
                jdbc.execute("CREATE TABLE " + table + "(tenant_id bigint, id bigint, deleted int, "
                        + "source_form_id varchar, source_fid varchar, source_bill_no varchar)");
                jdbc.update("INSERT INTO " + table + " VALUES (1, 7, 1, 'FORM:D:7', 'A', 'B1'), "
                        + "(1, 8, 0, 'LOCAL_MANUAL', 'C', 'B2')");
            }
            jdbc.execute("CREATE TABLE erp_kingdee_inventory_list(tenant_id bigint, deleted int, stock_org_number varchar, "
                    + "warehouse_number varchar, material_number varchar, lot_number varchar)");
            jdbc.update("INSERT INTO erp_kingdee_inventory_list VALUES (1, 1, 'O', 'W', 'P', 'L')");
            jdbc.execute("CREATE TABLE mes_pro_work_order(tenant_id bigint, deleted int, id bigint, code varchar)");
            jdbc.update("INSERT INTO mes_pro_work_order VALUES (1, 1, 42, 'ORDER')");
            jdbc.execute("CREATE TABLE mes_kingdee_bom_list(tenant_id bigint, deleted int, source_form_id varchar, "
                    + "source_fid varchar, source_line_key varchar)");
            jdbc.update("INSERT INTO mes_kingdee_bom_list VALUES (1,1,'ENG_BOM','A','1'), "
                    + "(1,0,'ENG_BOM','A','2'),(2,0,'ENG_BOM','A','2')");
            TenantUtils.execute(1L, () -> {
                assertTrue(picks.hasDeletedSource("FORM", "A"));
                assertTrue(feeds.hasDeletedSource("FORM", "A"));
                assertTrue(picks.hasLocalBill("B2"));
                assertTrue(feeds.hasLocalBill("B2"));
                assertTrue(details.hasDeletedLot("O", "W", "P", "L"));
                assertFalse(details.hasDeletedLot("O", "W", "P", "L2"));
                assertTrue(orders.hasDeletedOrder(42L, null));
                assertTrue(orders.hasDeletedOrder(null, "ORDER"));
                assertEquals(1, boms.deleteBySourceFid("A"));
                assertEquals(0, boms.deleteBySourceFid("A"));
                assertEquals(Set.of("1"), boms.deletedLineKeys("A"));
            });
            TenantUtils.execute(2L, () -> {
                assertFalse(picks.hasDeletedSource("FORM", "A"));
                assertFalse(feeds.hasDeletedSource("FORM", "A"));
                assertFalse(picks.hasLocalBill("B2"));
                assertFalse(details.hasDeletedLot("O", "W", "P", "L"));
                assertFalse(orders.hasDeletedOrder(42L, null));
                assertTrue(boms.deletedLineKeys("A").isEmpty());
                assertEquals(1, boms.deleteBySourceFid("A"));
            });
        }
    }
}
