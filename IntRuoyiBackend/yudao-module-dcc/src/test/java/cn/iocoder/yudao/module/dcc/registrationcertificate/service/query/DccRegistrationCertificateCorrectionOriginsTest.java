package cn.iocoder.yudao.module.dcc.registrationcertificate.service.query;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.junit.jupiter.api.Assertions.*;

class DccRegistrationCertificateCorrectionOriginsTest {
    private final JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(
            "jdbc:h2:mem:" + java.util.UUID.randomUUID() + ";DB_CLOSE_DELAY=-1"));
    private static final String KEY = "DIRECT_CORRECTION:INITIAL_EXPIRY_20261229:10";
    private static final String EXPIRY = """
            {"mode":"DIRECT","migration":"20261229_dcc_registration_initial_expiry","snapshotId":10}
            """;

    @BeforeEach
    void setup() {
        jdbc.execute("CREATE TABLE dcc_registration_certificate_snapshot(tenant_id bigint,id bigint,version_id bigint,deleted int)");
        jdbc.execute("INSERT INTO dcc_registration_certificate_snapshot VALUES(1,11,3,0),(1,12,3,0)");
        jdbc.execute("""
                CREATE TABLE dcc_registration_certificate_audit(tenant_id bigint,certificate_id bigint,
                version_id bigint,snapshot_id bigint,event_key varchar,actor_id bigint,detail_json varchar,
                result varchar,event_type varchar)
                """);
    }

    private void insert(int snapshot, String key, int actor, String json) {
        jdbc.update("INSERT INTO dcc_registration_certificate_audit VALUES(1,2,3,?,?,?,?,'SUCCESS','MODIFY_CERTIFICATE_ATTRIBUTES')",
                snapshot, key, actor, json);
    }

    private DccRegistrationCertificateCorrectionOrigins read() {
        return DccRegistrationCertificateCorrectionOrigins.read(jdbc, 1L, 2L, 3L);
    }

    @Test
    void expiryDoesNotClaimFilesOrHideLaterReplacements() {
        insert(11, KEY, 0, EXPIRY);
        insert(12, "DIRECT_CORRECTION:7:abc", 7, """
                {"mode":"DIRECT","fileChanges":[{"kind":"CERT","replacement":[{"id":42}]}]}
                """);
        var origins = read();
        assertNull(origins.snapshot(41L, "CERT"));
        assertEquals(12L, origins.snapshot(42L, "CERT"));
    }

    @Test
    void ordinaryCorrectionStillRequiresFileChanges() {
        insert(11, "DIRECT_CORRECTION:7:abc", 7, "{\"mode\":\"DIRECT\"}");
        assertEquals("修改记录缺少文件来源", assertThrows(ServiceException.class, this::read).getMessage());
    }

    @Test
    void mismatchedMigrationSnapshotIsRejected() {
        insert(11, KEY + "1", 0, EXPIRY);
        assertThrows(ServiceException.class, this::read);
    }
}
