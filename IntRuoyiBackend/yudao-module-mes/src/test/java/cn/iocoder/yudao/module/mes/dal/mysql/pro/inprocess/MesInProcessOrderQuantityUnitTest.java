package cn.iocoder.yudao.module.mes.dal.mysql.pro.inprocess;

import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.scripting.defaults.DefaultParameterHandler;
import org.apache.ibatis.scripting.xmltags.XMLLanguageDriver;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;
import java.sql.DriverManager;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class MesInProcessOrderQuantityUnitTest {
    @Test void actualProductUnitIsScopedToTheOrdersTenantAndNeverHardcodedToPieces() throws Exception {
        try (var connection = DriverManager.getConnection("jdbc:h2:mem:inprocessunits;MODE=MySQL", "sa", "")) {
            var statement = connection.createStatement();
            statement.execute("CREATE TABLE mes_pro_process_pool_active_order(id BIGINT,tenant_id BIGINT,work_order_id BIGINT,deleted INT)");
            statement.execute("CREATE TABLE mes_pro_work_order(id BIGINT,tenant_id BIGINT,product_id BIGINT,deleted INT)");
            statement.execute("CREATE TABLE mes_md_item(id BIGINT,tenant_id BIGINT,unit_measure_id BIGINT,deleted INT)");
            statement.execute("CREATE TABLE mes_md_unit_measure(id BIGINT,tenant_id BIGINT,name VARCHAR,deleted INT)");
            statement.execute("INSERT INTO mes_pro_process_pool_active_order VALUES(1,1,11,0),(2,1,12,0),(3,2,13,0),(4,1,14,0),(5,1,15,0)");
            statement.execute("INSERT INTO mes_pro_work_order VALUES(11,1,21,0),(12,1,22,0),(13,2,23,0),(14,1,24,0),(15,1,25,0)");
            statement.execute("INSERT INTO mes_md_item VALUES(21,1,31,0),(22,1,32,0),(23,2,31,0),(24,1,33,0),(25,1,NULL,0)");
            statement.execute("INSERT INTO mes_md_unit_measure VALUES(31,1,'支',0),(32,1,'盒',0),(33,2,'其他租户单位',0)");
            var config = new Configuration();
            var script = String.join("", MesInProcessOrderMapper.class.getMethod("selectQuantityUnits", Long.class,
                    Collection.class).getAnnotation(Select.class).value());
            var source = new XMLLanguageDriver().createSqlSource(config, script, Map.class);
            var params = Map.<String, Object>of("tenantId", 1L, "ids", List.of(1L, 2L, 3L, 4L, 5L));
            var bound = source.getBoundSql(params);
            var mapped = new MappedStatement.Builder(config, "units", source, SqlCommandType.SELECT).build();
            try (var query = connection.prepareStatement(bound.getSql())) {
                new DefaultParameterHandler(mapped, params, bound).setParameters(query);
                var rows = query.executeQuery();
                var units = new HashMap<Long, String>();
                while (rows.next()) units.put(rows.getLong("id"), rows.getString("quantity_unit"));
                assertEquals(Map.of(1L, "支", 2L, "盒"), units);
            }
        }
    }
}
