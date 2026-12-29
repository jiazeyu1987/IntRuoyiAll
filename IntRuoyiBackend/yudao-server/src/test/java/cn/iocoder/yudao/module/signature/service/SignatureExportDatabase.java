package cn.iocoder.yudao.module.signature.service;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.controller.admin.signature.governance.vo.SignatureGovernanceRecordPageReqVO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccElectronicSignatureImageDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccElectronicSignatureImageMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.signature.governance.SignatureGovernanceRecordMapper;
import cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureImageServiceImpl;
import cn.iocoder.yudao.module.dcc.signature.service.records.SignatureGovernanceRecordServiceImpl;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.signature.api.dto.*;
import cn.iocoder.yudao.module.signature.dal.mysql.ElectronicSignatureRecordMapper;
import cn.iocoder.yudao.module.system.dal.mysql.gxpaudit.*;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditServiceImpl;
import cn.iocoder.yudao.module.system.service.gxpaudit.SignatureCreationVerificationService;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.util.ReflectionTestUtils.setField;

/** Isolated test of the shared storage, verification and export chain after business authorization. */
public abstract class SignatureExportDatabase {
    static final LocalDateTime SIGNED = LocalDateTime.of(2026, 12, 24, 9, 0, 1);
    static final LocalDateTime COMPLETED = LocalDateTime.of(2026, 12, 23, 23, 59, 58);
    static final String REASON = "已逐项核对\n完成记录一致";
    static final String CODE = "BRE-SIGNED-17";
    static final String HASH = "a".repeat(64);

    private JdbcTemplate jdbc;
    private TransactionTemplate tx;
    private ElectronicSignatureTransactionExecutor writer;
    private SignatureGovernanceRecordMapper records;
    private SignatureGovernanceRecordServiceImpl service;
    private JsonNode image;
    private byte[] imageBytes;

    public static String extract(String json, String path) {
        if (json == null) return null;
        var node = JsonUtils.parseTree(json);
        for (String part : path.substring(2).split("\\.")) node = node.path(part);
        return node.isMissingNode() ? null : node.toString();
    }

    public static String unquote(String json) {
        return json == null ? null : JsonUtils.parseTree(json).asText();
    }

    public static boolean valid(String json) {
        if (json == null) return false;
        try {
            return JsonUtils.getObjectMapper().reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .readTree(json) != null;
        } catch (JsonProcessingException invalidJson) {
            return false;
        }
    }

    @BeforeEach
    void openDb() throws Exception {
        TenantContextHolder.setTenantId(1L);
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(99L).setTenantId(1L).setUserType(2),
                new MockHttpServletRequest());
        var ds = new DriverManagerDataSource("jdbc:h2:mem:esig_" + UUID.randomUUID()
                + ";MODE=MYSQL;DATABASE_TO_UPPER=false;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(ds);
        tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        var schema = Files.readString(Path.of("../yudao-module-signature/src/test/resources/sql/create_tables.sql"));
        jdbc.execute(schema.substring(0, schema.indexOf(';')));
        var auditSchema = Files.readString(Path.of("../yudao-module-dcc/src/test/resources/sql/dcc_b_gxp_audit_tables.sql"));
        for (String sql : auditSchema.split(";")) if (!sql.isBlank()) jdbc.execute(sql);
        jdbc.execute("ALTER TABLE gxp_audit_event ALTER COLUMN subject_id VARCHAR(2048)");
        jdbc.execute("CREATE TABLE system_users(id BIGINT PRIMARY KEY,tenant_id BIGINT,username VARCHAR,nickname VARCHAR,status INT,deleted BIT)");
        jdbc.update("INSERT INTO system_users VALUES(99,1,'operator','登录账号',0,FALSE)");
        jdbc.update("INSERT INTO gxp_audit_ledger_sequence(tenant_id,next_ledger_sequence) VALUES(1,1)");
        jdbc.update("""
                INSERT INTO gxp_audit_policy_activation(tenant_id,policy_version,policy_hash,request_id,actor_id,
                approval_reference,activated_at_utc,effective_after_sequence,canonical_activation_json,activation_hash)
                VALUES(1,'CROSS','fixture-policy','sign-export',99,'test',CURRENT_TIMESTAMP,0,'{}','fixture-activation')
                """);
        jdbc.update("""
                INSERT INTO gxp_audit_policy_operation(tenant_id,policy_version,operation_id,source_type,source_locator,
                domain,subject_type,action_type,reason_policy,signature_policy,state_policy,retention_class,test_ids,owner,applicability,active)
                VALUES(1,'CROSS','signature.record.create','SERVICE_METHOD','ElectronicSignatureTransactionExecutor.executeAuthenticated',
                'SIGNATURE','SIGNATURE_RECORD','CREATE','APPROVAL_DECISION','REQUIRED','PRESENT_TO_PRESENT',
                'GXP_ELECTRONIC_SIGNATURE','CROSS','SIGNATURE','GXP',TRUE)
                """);
        jdbc.execute("CREATE TABLE mes_pro_batch_record_execution(id BIGINT, tenant_id BIGINT, deleted BOOLEAN, execution_code VARCHAR)");
        jdbc.update("INSERT INTO mes_pro_batch_record_execution VALUES(17,1,FALSE,?),(17,2,FALSE,'FOREIGN')", CODE);
        jdbc.execute("CREATE TABLE ACT_HI_PROCINST(TENANT_ID_ VARCHAR, PROC_INST_ID_ VARCHAR, NAME_ VARCHAR)");
        jdbc.execute("CREATE TABLE ACT_HI_TASKINST(TENANT_ID_ VARCHAR, PROC_INST_ID_ VARCHAR, ID_ VARCHAR, NAME_ VARCHAR)");
        jdbc.update("INSERT INTO ACT_HI_PROCINST VALUES('1','pr1','申请审核'),('2','pr1','FOREIGN')");
        jdbc.update("INSERT INTO ACT_HI_TASKINST VALUES('1','pr1','t1','部门审批'),('2','pr1','t1','FOREIGN')");
        jdbc.execute("CREATE ALIAS SIG_EXTRACT FOR '" + SignatureExportDatabase.class.getName() + ".extract'");
        jdbc.execute("CREATE ALIAS SIG_UNQUOTE FOR '" + SignatureExportDatabase.class.getName() + ".unquote'");
        jdbc.execute("CREATE ALIAS SIG_VALID FOR '" + SignatureExportDatabase.class.getName() + ".valid'");

        var config = new MybatisConfiguration();
        config.setMapUnderscoreToCamelCase(true);
        var factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(ds);
        factory.setConfiguration(config);
        factory.setGlobalConfig(new GlobalConfig()
                .setMetaObjectHandler(new cn.iocoder.yudao.framework.mybatis.core.handler.DefaultDBFieldHandler())
                .setDbConfig(new GlobalConfig.DbConfig().setIdType(IdType.AUTO)));
        var page = new MybatisPlusInterceptor();
        page.addInnerInterceptor(new PaginationInnerInterceptor(com.baomidou.mybatisplus.annotation.DbType.H2));
        factory.setPlugins(page);
        var session = new SqlSessionTemplate(Objects.requireNonNull(factory.getObject()));
        for (var mapper : List.of(ElectronicSignatureRecordMapper.class, GxpAuditEventMapper.class,
                GxpAuditLedgerSequenceMapper.class, GxpAuditPolicyOperationMapper.class,
                GxpAuditPolicyActivationMapper.class, GxpAuditEventRelationMapper.class, AdminUserMapper.class)) {
            config.addMapper(mapper);
        }
        var file = "/mapper/signature/governance/SignatureGovernanceRecordMapper.xml";
        try (var stream = Objects.requireNonNull(getClass().getResourceAsStream(file))) {
            // Translate MySQL expressions only. Run both mapped statements without replacing business branches.
            String xml = new String(stream.readAllBytes(), StandardCharsets.UTF_8)
                    .replace("CONVERT(", "(").replace(" USING utf8mb4)", ")")
                    .replace("JSON_EXTRACT(", "SIG_EXTRACT(").replace("JSON_UNQUOTE(", "SIG_UNQUOTE(")
                    .replace("JSON_VALID(", "SIG_VALID(")
                    .replace(" AS UNSIGNED", " AS BIGINT").replace(" AS BINARY)", " AS VARBINARY)")
                    .replace(" AS CHAR)", " AS VARCHAR)").replace("b'0'", "FALSE");
            new XMLMapperBuilder(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), config, file,
                    config.getSqlFragments()).parse();
        }
        records = session.getMapper(SignatureGovernanceRecordMapper.class);
        var ledger = new GxpAuditServiceImpl();
        var events = session.getMapper(GxpAuditEventMapper.class);
        setField(ledger, "auditEventMapper", events);
        setField(ledger, "ledgerSequenceMapper", session.getMapper(GxpAuditLedgerSequenceMapper.class));
        setField(ledger, "policyOperationMapper", session.getMapper(GxpAuditPolicyOperationMapper.class));
        setField(ledger, "policyActivationMapper", session.getMapper(GxpAuditPolicyActivationMapper.class));
        setField(ledger, "eventRelationMapper", session.getMapper(GxpAuditEventRelationMapper.class));
        setField(ledger, "adminUserMapper", session.getMapper(AdminUserMapper.class));
        var signatures = session.getMapper(ElectronicSignatureRecordMapper.class);
        writer = new ElectronicSignatureTransactionExecutor(signatures, ledger);
        var creation = new SignatureCreationVerificationService();
        setField(creation, "auditEventMapper", events);
        var query = new ElectronicSignatureQueryServiceImpl();
        setField(query, "signatureRecordMapper", signatures);
        setField(query, "signatureCreationVerificationService", creation);
        var source = new BufferedImage(61, 21, BufferedImage.TYPE_INT_RGB);
        source.setRGB(8, 4, 0xff204080);
        var buffer = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(source, "png", buffer));
        imageBytes = buffer.toByteArray();
        var hash = cn.hutool.crypto.digest.DigestUtil.sha256Hex(imageBytes);
        image = JsonUtils.parseTree("""
                {"state":"CAPTURED","snapshot":{"imageId":"501","versionNo":"1","fileId":"1501","fileUrl":"signed.png",
                "contentType":"image/png","fileSize":"%d","imageStatus":"ACTIVE","verifiedStatus":"VALID","sha256":"%s"}}
                """.formatted(imageBytes.length, hash));
        var storage = mock(FileService.class);
        when(storage.getFile(1501L)).thenReturn(FileDO.builder().id(1501L).configId(7L).path("signed.png").build());
        when(storage.getFileContent(7L, "signed.png")).thenAnswer(call -> imageBytes);
        var catalog = mock(DccElectronicSignatureImageMapper.class);
        when(catalog.selectById(501L)).thenReturn(DccElectronicSignatureImageDO.builder()
                .id(501L).fileId(1501L).sha256(hash).fileName("signed.png").build());
        var images = new DccElectronicSignatureImageServiceImpl();
        setField(images, "signatureImageMapper", catalog);
        setField(images, "fileService", storage);
        service = new SignatureGovernanceRecordServiceImpl(records, images, query);
    }

    @AfterEach
    void closeDb() {
        TenantContextHolder.clear();
        SecurityContextHolder.clearContext();
        if (jdbc != null) jdbc.execute("SHUTDOWN");
    }

    record Expected(String source, String code, Long businessId, String name, String opinion) {}

    String roundtrip(SignatureActionDefinition action, SignatureSubjectSnapshot subject, String reason,
                     LocalDateTime completed, boolean employee, Expected expected) throws Exception {
        var command = new ElectronicSignatureCommand(action.moduleCode(), action.actionCode(), action.subjectType(),
                subject.subjectId(), subject.subjectVersion(), null, reason, "test-" + UUID.randomUUID(),
                completed == null ? null : completed.format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")),
                completed == null ? null : "Asia/Shanghai");
        var identity = new AuthorizedSignatureIdentity(employee ? "MES_EMPLOYEE_PROFILE" : "SYSTEM_USER",
                employee ? 101L : 99L, employee ? "生产员工" : "签署人原名");
        var signer = new ElectronicSignatureTransactionExecutor.Signer(identity, 99L,
                employee ? "SESSION_PLUS_EMPLOYEE_PROFILE_PASSWORD" : "SESSION_PLUS_PASSWORD",
                employee ? JsonUtils.parseTree("{\"state\":\"NOT_REQUIRED\",\"snapshot\":null}") : image);
        var receipt = tx.execute(t -> writer.executeAuthenticated(command, subject, action, signer, SIGNED, false, HASH));
        assertNotNull(receipt);
        assertEquals(completed, receipt.businessOccurredAt());
        assertEquals(SIGNED, receipt.signedAt());
        String id = "UNIFIED-" + receipt.signatureId();
        var search = new SignatureGovernanceRecordPageReqVO();
        search.setSignatureId(String.valueOf(receipt.signatureId()));
        search.setKeyword(expected.code() == null ? id : expected.code());
        search.setActionCode(action.actionCode());
        search.setSourceCodes(List.of(expected.source()));
        if (completed != null) search.setBusinessOccurredAt(new LocalDateTime[] { completed, completed });
        var page = service.getPage(search);
        assertEquals(1, page.getTotal());
        assertEquals(1, page.getList().size());
        var row = records.selectSignatureRecordByGlobalId(id);
        for (var item : List.of(page.getList().get(0), row)) {
            assertEquals(id, item.getGlobalId());
            assertEquals(action.actionCode(), item.getActionCode());
            assertEquals(action.meaningLabel(), item.getMeaningLabel());
            assertEquals(expected.source(), item.getSourceCode());
            assertEquals(expected.code(), item.getBusinessRecordCode());
            assertEquals(expected.businessId(), item.getBusinessRecordId());
            assertEquals(expected.name(), item.getBusinessRecordName());
            assertEquals(identity.displayName(), item.getSignerName());
            assertEquals(expected.opinion(), item.getComment());
            assertEquals(SIGNED, item.getSignedAt());
            assertEquals(completed, item.getBusinessOccurredAt());
        }
        search.setBusinessOccurredAt(new LocalDateTime[] { SIGNED.minusSeconds(1), SIGNED });
        assertEquals(0, service.getPage(search).getTotal());
        search.setBusinessOccurredAt(null);
        search.setSignerUserId(identity.signerId());
        assertEquals(employee ? 0 : 1, service.getPage(search).getTotal());
        var detail = service.getEvidence(id);
        assertEquals("VALID", detail.verification().verificationStatus(), detail.verification().reasonCodes().toString());
        assertEquals("CONSISTENT", detail.verification().auditBindingStatus());
        assertEquals("CONSISTENT", detail.verification().timeConsistencyStatus());
        assertEquals(receipt.evidenceHash(), detail.evidence().evidenceHash());
        assertEquals(action.moduleCode(), detail.evidence().moduleCode());
        assertEquals(action.actionCode(), detail.evidence().actionCode());
        assertEquals(subject.subjectVersion(), detail.evidence().subjectVersion());
        assertEquals(subject.subjectId(), detail.evidence().subjectId());
        assertEquals(reason, detail.evidence().reason());
        assertEquals(completed, detail.evidence().businessOccurredAt());
        assertEquals(SIGNED, detail.evidence().signedAt());
        assertEquals(identity.displayName(), detail.evidence().actorDisplayName());
        var report = service.exportRecordPdf(id);
        try (var pdf = PDDocument.load(report.content())) {
            String text = new PDFTextStripper().getText(pdf).replaceAll("\\s+", "");
            assertTrue(text.contains("签名编号：" + id), text);
            assertTrue(text.contains("签名人：" + identity.displayName()), text);
            assertTrue(text.contains("签名原因：" + action.meaningLabel().replace(" ", "")), text);
            assertTrue(text.contains("签名时间：2026-12-2409:00:01"), text);
            assertEquals(completed != null, text.contains("实际完成时间（北京时间）"), text);
            if (completed != null) assertTrue(text.contains("实际完成时间（北京时间）：2026-12-2323:59:58"), text);
            assertTrue(text.contains("完整签署意见：" + Objects.toString(expected.opinion(), "-").replaceAll("\\s+", "")), text);
            assertTrue(text.contains("业务记录：" + Objects.toString(expected.code(), "-") + "/"
                    + Objects.toString(expected.businessId(), "-")), text);
            assertFalse(text.contains("FOREIGN") || text.contains("submissionIdempotencyKey")
                    || text.contains("payloadHash") || text.contains("MES_BATCH_RECORD"), text);
            assertTrue(text.contains(receipt.evidenceHash()), text);
            var resources = pdf.getPage(0).getResources();
            var names = resources.getXObjectNames().iterator();
            if (employee) {
                assertFalse(names.hasNext());
                assertTrue(text.contains("该签署方式无需签名图片"));
            } else {
                var signedImage = assertInstanceOf(PDImageXObject.class, resources.getXObject(names.next()));
                assertEquals(0xff204080, signedImage.getImage().getRGB(8, 4));
                assertFalse(names.hasNext());
            }
        }
        return id;
    }

    void assertStoredSignature(String id, String expectedName, String expectedReviewSourceName) {
        var search = new SignatureGovernanceRecordPageReqVO();
        search.setSignatureId(id.substring("UNIFIED-".length()));
        var page = service.getPage(search);
        assertEquals(1, page.getTotal());
        assertEquals(expectedName, page.getList().get(0).getBusinessRecordName());
        assertEquals(expectedName, records.selectSignatureRecordByGlobalId(id).getBusinessRecordName());
        var detail = service.getEvidence(id);
        assertEquals(expectedReviewSourceName, JsonUtils.parseTree(detail.evidence().canonicalContentJson())
                .path("reviewSourceName").asText());
        assertEquals(SIGNED, detail.evidence().signedAt());
        assertEquals("VALID", detail.verification().verificationStatus());
    }

    void requireValidEvidenceForExport(String id) {
        var original = imageBytes;
        imageBytes = new byte[] { 4, 5 };
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () -> service.exportRecordPdf(id));
        imageBytes = original;
        jdbc.update("UPDATE system_electronic_signature SET business_occurred_at = ? WHERE id = ?",
                COMPLETED.minusSeconds(1), Long.parseLong(id.substring("UNIFIED-".length())));
        assertEquals("MISMATCH", service.getEvidence(id).verification().digestStatus());
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () -> service.exportRecordPdf(id));
    }
}
