package cn.iocoder.yudao.module.erp.dal.mysql.product;

import org.apache.ibatis.annotations.Select;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ErpProductDeleteReferenceTest {
    private static final List<String> TABLES = List.of("erp_stock", "erp_stock_record",
            "erp_stock_in_item", "erp_stock_out_item", "erp_stock_move_item", "erp_stock_check_item",
            "erp_purchase_order_items", "erp_purchase_in_items", "erp_purchase_return_items",
            "erp_sale_order_items", "erp_sale_out_items", "erp_sale_return_items");

    @Test
    void everyBusinessReferenceBlocksOnlyItsOwnActiveProductAndTenant() throws Exception {
        String sql = String.join(" ", ErpProductMapper.class
                .getMethod("hasBusinessReferences", Long.class, Long.class).getAnnotation(Select.class).value())
                .replace("#{id}", "?").replace("#{tenantId}", "?");
        try (Connection connection = DriverManager.getConnection("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL")) {
            for (String table : TABLES) {
                connection.createStatement().execute("CREATE TABLE " + table
                        + " (product_id BIGINT, tenant_id BIGINT, deleted INT)");
            }
            assertFalse(referenced(connection, sql));
            for (String table : TABLES) {
                try (var statement = connection.createStatement()) {
                    statement.execute("INSERT INTO " + table + " VALUES (7, 999, 0), (8, 123, 0), (7, 123, 1)");
                    assertFalse(referenced(connection, sql), table + " must ignore other tenant/product/deleted row");
                    statement.execute("INSERT INTO " + table + " VALUES (7, 123, 0)");
                    assertTrue(referenced(connection, sql), table + " must prevent deleting referenced product");
                    statement.execute("DELETE FROM " + table);
                }
            }
        }
    }

    private boolean referenced(Connection connection, String sql) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int index = 0; index < TABLES.size(); index++) {
                statement.setLong(index * 2 + 1, 7L);
                statement.setLong(index * 2 + 2, 123L);
            }
            try (var rows = statement.executeQuery()) {
                assertTrue(rows.next());
                return rows.getBoolean(1);
            }
        }
    }
}
