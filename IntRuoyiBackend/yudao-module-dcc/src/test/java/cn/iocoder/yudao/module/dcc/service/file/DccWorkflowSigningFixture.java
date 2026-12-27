package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.module.signature.dal.mysql.ElectronicSignatureRecordMapper;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureQueryServiceImpl;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureServiceImpl;
import cn.iocoder.yudao.module.system.api.signature.SignatureAuthenticationApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.system.dal.mysql.gxpaudit.*;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditServiceImpl;
import cn.iocoder.yudao.module.system.service.gxpaudit.SignatureCreationVerificationService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;
import static org.springframework.test.util.ReflectionTestUtils.setField;

/** Real signature writer, projection and creation audit in the workflow's own H2 transaction. */
final class DccWorkflowSigningFixture implements AutoCloseable {
    private final JdbcTemplate jdbc;
    private final boolean nativeWorkflow;
    final ElectronicSignatureServiceImpl signatures = new ElectronicSignatureServiceImpl(Clock.systemUTC());
    final ElectronicSignatureQueryServiceImpl query = new ElectronicSignatureQueryServiceImpl();

    DccWorkflowSigningFixture(JdbcTemplate jdbc, SqlSessionTemplate sql, AdminUserService accounts,
                              DccElectronicSignatureImageService images, DccControlledFileSignatureEvidenceService evidence,
                              boolean nativeWorkflow) throws Exception {
        this.jdbc = jdbc;
        this.nativeWorkflow = nativeWorkflow;
        try (var conn = jdbc.getDataSource().getConnection()) {
            assertTrue(conn.getMetaData().getURL().startsWith("jdbc:h2:mem:"));
        }
        var ddl = Files.readString(Path.of("../yudao-module-signature/src/test/resources/sql/create_tables.sql"));
        jdbc.execute(ddl.substring(0, ddl.indexOf(';')));
        jdbc.execute("ALTER TABLE system_electronic_signature ALTER COLUMN canonical_content_json VARCHAR(65535)");
        DccDelayedSignatureRoundtripTest.installSignatureView(jdbc);
        if (nativeWorkflow) {
            new ResourceDatabasePopulator(new ClassPathResource("sql/dcc_b_gxp_audit_tables.sql")).execute(jdbc.getDataSource());
            jdbc.execute("CREATE TABLE IF NOT EXISTS system_users(id BIGINT PRIMARY KEY,tenant_id BIGINT,status INT,username VARCHAR(64),nickname VARCHAR(128),deleted BIT DEFAULT 0)");
            jdbc.update("INSERT INTO gxp_audit_ledger_sequence(tenant_id,next_ledger_sequence) VALUES(1,1)");
            jdbc.update("""
                    INSERT INTO gxp_audit_policy_activation(tenant_id,policy_version,policy_hash,request_id,actor_id,
                    approval_reference,activated_at_utc,effective_after_sequence,canonical_activation_json,activation_hash)
                    VALUES(1,'NATIVE','fixture-policy-hash','fixture-native',99,'isolated-test',CURRENT_TIMESTAMP,0,'{}','fixture-activation-hash')
                    """);
        }
        jdbc.execute("ALTER TABLE gxp_audit_event ALTER COLUMN subject_id VARCHAR(2048)");
        jdbc.execute("ALTER TABLE gxp_audit_event ALTER COLUMN idempotency_key VARCHAR(512)");
        jdbc.update("""
                INSERT INTO gxp_audit_policy_operation(tenant_id,policy_version,operation_id,source_type,source_locator,
                    domain,subject_type,action_type,reason_policy,signature_policy,state_policy,retention_class,
                    test_ids,owner,applicability,active)
                VALUES(1,?,'signature.record.create','SERVICE_METHOD','ElectronicSignatureTransactionExecutor.executeAuthenticated',
                    'SIGNATURE','SIGNATURE_RECORD','CREATE','APPROVAL_DECISION','REQUIRED','PRESENT_TO_PRESENT',
                    'GXP_ELECTRONIC_SIGNATURE','WORKFLOW','DCC','GXP',TRUE)
                """, nativeWorkflow ? "NATIVE" : "IC30-ISOLATED");
        var audit = new GxpAuditServiceImpl();
        var events = mapper(sql, GxpAuditEventMapper.class);
        setField(audit, "auditEventMapper", events);
        setField(audit, "ledgerSequenceMapper", mapper(sql, GxpAuditLedgerSequenceMapper.class));
        setField(audit, "policyOperationMapper", mapper(sql, GxpAuditPolicyOperationMapper.class));
        setField(audit, "policyActivationMapper", mapper(sql, GxpAuditPolicyActivationMapper.class));
        setField(audit, "eventRelationMapper", mapper(sql, GxpAuditEventRelationMapper.class));
        setField(audit, "adminUserMapper", mapper(sql, AdminUserMapper.class));
        var auth = mock(SignatureAuthenticationApi.class);
        when(auth.identityDomain()).thenReturn("SYSTEM_USER");
        when(auth.credentialType(anyLong())).thenReturn("PASSWORD");
        var users = mock(AdminUserApi.class);
        when(users.getUser(anyLong())).thenAnswer(call -> {
            var user = accounts.getUser(call.getArgument(0));
            if (nativeWorkflow) {
                jdbc.update("MERGE INTO system_users(id,tenant_id,status,username,nickname,deleted) KEY(id) VALUES(?,1,0,?,?,0)",
                        user.getId(), user.getUsername(), user.getNickname());
            }
            return new AdminUserRespDTO().setId(user.getId()).setNickname(user.getNickname()).setTenantId(1L);
        });
        var adapter = new DccControlledFileSignatureSubjectAdapter();
        setField(adapter, "signatureEvidenceService", evidence);
        var facts = mapper(sql, ElectronicSignatureRecordMapper.class);
        setField(signatures, "signatureRecordMapper", facts);
        setField(signatures, "subjectAdapters", List.of(adapter));
        setField(signatures, "authenticationProviders", List.of(auth));
        setField(signatures, "signatureImages", new DccSignatureImageProvider(images));
        setField(signatures, "adminUserApi", users);
        setField(signatures, "gxpAuditService", audit);
        var creation = new SignatureCreationVerificationService();
        setField(creation, "auditEventMapper", events);
        setField(query, "signatureRecordMapper", facts);
        setField(query, "signatureCreationVerificationService", creation);
    }

    private static <T> T mapper(SqlSessionTemplate session, Class<T> type) {
        if (!session.getConfiguration().hasMapper(type)) session.getConfiguration().addMapper(type);
        return session.getMapper(type);
    }

    @Override
    public void close() {
        jdbc.execute("CREATE OR REPLACE VIEW dcc_file_signature_fact AS SELECT * FROM dcc_controlled_file_signature");
        jdbc.update("DELETE FROM system_electronic_signature WHERE tenant_id=1");
        if (nativeWorkflow) {
            new ResourceDatabasePopulator(new ClassPathResource("sql/dcc_b_gxp_audit_clean.sql")).execute(jdbc.getDataSource());
        }
    }
}
