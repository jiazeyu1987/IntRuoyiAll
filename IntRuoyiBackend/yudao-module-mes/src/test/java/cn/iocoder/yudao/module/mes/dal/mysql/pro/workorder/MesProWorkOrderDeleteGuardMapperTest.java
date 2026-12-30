package cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder;

import org.apache.ibatis.annotations.Select;
import org.junit.jupiter.api.*;
import java.sql.*;
import java.util.*;
import java.util.regex.*;
import static org.junit.jupiter.api.Assertions.*;

/** 仅使用隔离的内存数据库验证删除保护SQL，不访问运行环境。 */
class MesProWorkOrderDeleteGuardMapperTest {
    private Connection connection;
    private String sql;
    private final Set<String> tables = new LinkedHashSet<>();
    private static final long ID = 2137813626259447809L;
    private static final String CODE = "DELETE-OWN";

    @BeforeEach void prepare() throws Exception {
        connection = DriverManager.getConnection("jdbc:h2:mem:workorder_delete_" + UUID.randomUUID() + ";MODE=MySQL");
        sql = String.join(" ", MesProWorkOrderDeleteGuardMapper.class
                .getMethod("selectRetainReason", Long.class, Long.class, String.class).getAnnotation(Select.class).value());
        var matcher = Pattern.compile("FROM ([a-z_]+)").matcher(sql);
        while (matcher.find()) tables.add(matcher.group(1));
        for (String table : tables) execute("CREATE TABLE " + table + " (id BIGINT PRIMARY KEY, tenant_id BIGINT, work_order_id BIGINT, work_order_code VARCHAR(128), production_order_no VARCHAR(128), source_bill_no VARCHAR(128), deleted BOOLEAN)");
    }
    @AfterEach void close() throws Exception { if (connection != null) connection.close(); }
    private void execute(String value) throws SQLException {
        try (var statement = connection.createStatement()) { statement.execute(value); }
    }
    private String query(long tenantId) throws SQLException {
        var names = new ArrayList<String>();
        var matcher = Pattern.compile("#\\{(\\w+)}").matcher(sql);
        while (matcher.find()) names.add(matcher.group(1));
        String prepared = sql.replaceAll("#\\{\\w+}", "?");
        try (var statement = connection.prepareStatement(prepared)) {
            for (int index = 0; index < names.size(); index++) {
                Object value = switch (names.get(index)) {
                    case "tenantId" -> tenantId;
                    case "workOrderId" -> ID;
                    case "workOrderCode" -> CODE;
                    default -> throw new IllegalStateException("Unknown parameter");
                };
                statement.setObject(index + 1, value);
            }
            try (var result = statement.executeQuery()) { assertTrue(result.next()); return result.getString(1); }
        }
    }
    @Test void everyDirectReferenceIncludingDeletedHistoryBlocksOnlySameTenant() throws Exception {
        for (String table : tables) {
            if (table.equals("mes_kingdee_production_order_sync_record") || table.startsWith("erp_")
                    || table.equals("mes_pro_feedback_import_record")
                    || table.equals("mes_pro_process_pool_active_order_pick_list_binding_item")) continue;
            execute("INSERT INTO " + table + " (id,tenant_id,work_order_id,deleted) VALUES (1,2," + ID + ",TRUE)");
            assertNull(query(1), table);
            assertNotNull(query(2), table);
            execute("DELETE FROM " + table);
        }
    }
    @Test void codeReferencesAndErpSourceBillReferencesBlockWithoutLocalId() throws Exception {
        for (String table : List.of("mes_kingdee_production_material_list", "erp_kingdee_production_pick_list_item",
                "erp_kingdee_production_replenishment_list_item", "mes_pro_process_pool_active_order_pick_list_binding_item")) {
            execute("INSERT INTO " + table + " (id,tenant_id,production_order_no,deleted) VALUES (1,2,'" + CODE + "',TRUE)");
            assertNull(query(1), table);
            assertNotNull(query(2), table);
            execute("DELETE FROM " + table);
        }
        execute("INSERT INTO mes_pro_feedback_import_record (id,tenant_id,work_order_code,deleted) VALUES (1,1,'" + CODE + "',TRUE)");
        assertNotNull(query(1));
        execute("DELETE FROM mes_pro_feedback_import_record");
        execute("INSERT INTO mes_kingdee_production_order_sync_record (id,tenant_id,work_order_id,source_bill_no,deleted) VALUES (1,1," + ID + ",'ERP-BILL',TRUE)");
        assertNull(query(1), "ERP identity alone is retained and does not prevent logical deletion");
        execute("INSERT INTO erp_kingdee_production_pick_list_item (id,tenant_id,production_order_no,deleted) VALUES (1,1,'ERP-BILL',TRUE)");
        assertNotNull(query(1));
        assertNull(query(2));
    }
}
