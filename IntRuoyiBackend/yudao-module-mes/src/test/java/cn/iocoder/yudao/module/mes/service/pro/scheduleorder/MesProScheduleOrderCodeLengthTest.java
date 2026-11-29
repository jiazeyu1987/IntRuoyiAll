package cn.iocoder.yudao.module.mes.service.pro.scheduleorder;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MesProScheduleOrderCodeLengthTest {

    @Test
    void migrationShouldPreserveFullLegalSourceCodeAndScheduleAuditCode() throws Exception {
        verifyRoundTrip("SIM-COPY-SIM-COPY-881MO000021-4645a729e1b6c44ddb1f3f22b1361fb18");
    }

    @Test
    void migrationShouldAcceptMaximumLengthSourceCode() throws Exception {
        verifyRoundTrip("X".repeat(64));
    }

    private void verifyRoundTrip(String sourceCode) throws Exception {
        String scheduleCode = "SCH-" + sourceCode + "-20261129-0001";
        assertTrue(sourceCode.length() <= 64);
        assertTrue(scheduleCode.length() > 64);
        try (Connection connection = DriverManager.getConnection(
                "jdbc:h2:mem:scheduling_code_" + UUID.randomUUID() + ";MODE=MySQL", "sa", "")) {
            var statement = connection.createStatement();
            statement.execute("CREATE TABLE mes_pro_work_order (id bigint PRIMARY KEY, code varchar(64))");
            statement.execute("CREATE TABLE mes_pro_schedule_order (id bigint PRIMARY KEY, code varchar(64) NOT NULL, "
                    + "work_order_id bigint REFERENCES mes_pro_work_order(id), erp_work_order_code varchar(64))");
            statement.execute("CREATE TABLE mes_pro_schedule_order_operation_log (schedule_order_id bigint "
                    + "REFERENCES mes_pro_schedule_order(id), schedule_order_code varchar(64))");
            try (var source = connection.prepareStatement("INSERT INTO mes_pro_work_order VALUES (?, ?)")) {
                source.setLong(1, 2125975780738961875L);
                source.setString(2, sourceCode);
                source.executeUpdate();
            }
            try (var order = connection.prepareStatement("INSERT INTO mes_pro_schedule_order VALUES (?, ?, ?, ?)")) {
                order.setLong(1, 1L);
                order.setString(2, scheduleCode);
                order.setLong(3, 2125975780738961875L);
                order.setString(4, sourceCode);
                assertEquals("22001", assertThrows(SQLException.class, order::executeUpdate).getSQLState());

                String migration = Files.readString(migrationPath()).replaceAll("(?m)^--[^\\r\\n]*", "");
                for (String sql : migration.split(";")) {
                    if (!sql.isBlank()) {
                        statement.execute(sql);
                    }
                }
                assertEquals(1, order.executeUpdate());
            }
            try (var audit = connection.prepareStatement("INSERT INTO mes_pro_schedule_order_operation_log VALUES (?, ?)")) {
                audit.setLong(1, 1L);
                audit.setString(2, scheduleCode);
                assertEquals(1, audit.executeUpdate());
            }
            try (var result = statement.executeQuery("SELECT s.code, s.erp_work_order_code, w.id, w.code, "
                    + "a.schedule_order_code FROM mes_pro_schedule_order s JOIN mes_pro_work_order w "
                    + "ON s.work_order_id=w.id JOIN mes_pro_schedule_order_operation_log a ON a.schedule_order_id=s.id")) {
                assertTrue(result.next());
                assertEquals(scheduleCode, result.getString(1));
                assertEquals(sourceCode, result.getString(2));
                assertEquals(2125975780738961875L, result.getLong(3));
                assertEquals(sourceCode, result.getString(4));
                assertEquals(scheduleCode, result.getString(5));
            }
        }
    }

    private Path migrationPath() {
        Path directory = Path.of("").toAbsolutePath();
        while (directory != null) {
            Path candidate = directory.resolve("sql/mysql/20261129_mainchain_scheduling_code_length.sql");
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
            directory = directory.getParent();
        }
        throw new IllegalStateException("Scheduling code length migration not found from module working directory");
    }
}
