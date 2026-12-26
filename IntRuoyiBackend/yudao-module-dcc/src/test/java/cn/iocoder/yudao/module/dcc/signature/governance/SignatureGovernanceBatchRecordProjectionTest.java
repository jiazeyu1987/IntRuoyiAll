package cn.iocoder.yudao.module.dcc.signature.governance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.dcc.controller.admin.signature.governance.SignatureGovernanceController;
import cn.iocoder.yudao.module.dcc.controller.admin.signature.governance.vo.SignatureGovernanceRecordPageReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.signature.governance.vo.SignatureGovernanceRecordRespVO;
import cn.iocoder.yudao.module.dcc.dal.mysql.signature.governance.SignatureGovernanceRecordMapper;
import cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureImageService;
import cn.iocoder.yudao.module.dcc.signature.service.records.SignatureGovernanceRecordService;
import cn.iocoder.yudao.module.dcc.signature.service.records.SignatureGovernanceRecordServiceImpl;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureQueryService;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureEvidenceDTO;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureVerificationDTO;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.session.Configuration;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.sql.Connection;
import java.sql.DriverManager;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SignatureGovernanceBatchRecordProjectionTest extends BaseMockitoUnitTest {
    private static final String EXECUTION_ID =
            "JSON_UNQUOTE(JSON_EXTRACT(sig.canonical_content_json, '$.executionId'))";
    private static final String CODE_BRANCH = "THEN batch_execution.execution_code";
    private static final String BRE = "BRE-20261225-001";

    @Test
    void pageAndEvidenceQueriesUseTheSameOptionalTenantScopedExecutionCode() throws Exception {
        var request = new SignatureGovernanceRecordPageReqVO();
        request.setKeyword(BRE);
        request.setSignerUserId(101L);
        for (String method : List.of("selectSignatureRecordPage", "selectSignatureRecordByGlobalId")) {
            String sql = boundSql(method, request);
            assertNotNull(CCJSqlParserUtil.parse(sql));
            String join = executionJoin(sql);
            assertTrue(join.startsWith("LEFT JOIN mes_pro_batch_record_execution batch_execution ON "));
            assertTrue(join.contains("batch_execution.tenant_id = sig.tenant_id"));
            assertTrue(join.contains("batch_execution.deleted = b'0'"));
            assertTrue(join.contains("CAST(batch_execution.id AS CHAR) = " + EXECUTION_ID));
            assertTrue(join.contains("sig.module_code = 'MES' AND sig.subject_type = 'MES_BATCH_RECORD'"));
            assertTrue(join.contains(EXECUTION_ID + " REGEXP '^[1-9][0-9]*$'"));
            assertTrue(join.contains("sig.action_code IN ('SUBMIT','FORM_REVIEW','FIELD_CHANGE','REVIEW_APPROVE','APPROVE','REJECT','ARCHIVE_SEAL','RECORD_CHANGE_REQUEST')"));
            assertTrue(sql.contains("WHERE sig.deleted = b'0'"));
            assertFalse(sql.substring(sql.indexOf("WHERE sig.deleted")).contains("batch_execution."),
                    "Missing or deleted executions must not remove the original signature row");
            String branch = executionCodeBranch(sql);
            assertTrue(branch.endsWith(CODE_BRANCH));
            assertFalse(branch.contains("COALESCE"));
            assertFalse(branch.contains("AS UNSIGNED"));
            if ("selectSignatureRecordPage".equals(method)) {
                assertTrue(sql.contains("fact.business_record_code LIKE CONCAT('%', ?, '%')"));
                assertTrue(sql.contains("fact.signer_domain = 'SYSTEM_USER' AND fact.signer_user_id = ?"));
            }
        }
    }

    @Test
    void executionCodeJoinKeepsEverySignatureAndNeverBorrowsAnotherTenantsOrDeletedCode() throws Exception {
        String sql = boundSql("selectSignatureRecordPage", new SignatureGovernanceRecordPageReqVO());
        // Evaluate the actual mapper JOIN and CASE branch in H2. JSON extraction is supplied as
        // a fixture text column, while MySQL's bit literal and unbounded CHAR cast use H2 syntax.
        String projected = "SELECT sig.id, sig.actor_id, sig.signer_domain, CASE "
                + h2(executionCodeBranch(sql)) + " ELSE NULL END AS business_record_code "
                + "FROM signature_fixture sig " + h2(executionJoin(sql))
                + " WHERE sig.tenant_id = 183 AND sig.deleted = FALSE";
        try (var connection = DriverManager.getConnection("jdbc:h2:mem:signature_bre_projection;MODE=MySQL")) {
            try (var statement = connection.createStatement()) {
                statement.execute("CREATE TABLE signature_fixture (id BIGINT, tenant_id BIGINT, deleted BOOLEAN, "
                        + "module_code VARCHAR, subject_type VARCHAR, action_code VARCHAR, snapshot_execution_id VARCHAR, "
                        + "actor_id BIGINT, signer_domain VARCHAR)");
                statement.execute("CREATE TABLE mes_pro_batch_record_execution "
                        + "(id BIGINT, tenant_id BIGINT, deleted BOOLEAN, execution_code VARCHAR)");
                statement.execute("INSERT INTO mes_pro_batch_record_execution VALUES "
                        + "(81001,183,FALSE,'" + BRE + "'), (81001,184,FALSE,'FOREIGN-SAME-ID'), "
                        + "(81002,183,TRUE,'DELETED-BRE'), (81003,184,FALSE,'FOREIGN-ONLY-BRE')");
            }
            List<String> actions = List.of("SUBMIT", "FORM_REVIEW", "FIELD_CHANGE", "REVIEW_APPROVE", "APPROVE", "REJECT", "ARCHIVE_SEAL");
            for (int index = 0; index < actions.size(); index++) {
                insertSignature(connection, index + 1, "MES", actions.get(index), "81001", 101L, "SYSTEM_USER");
            }
            insertSignature(connection, 8, "MES", "SUBMIT", "81002", 101L, "SYSTEM_USER");
            insertSignature(connection, 9, "MES", "SUBMIT", "81003", 101L, "SYSTEM_USER");
            insertSignature(connection, 10, "MES", "SUBMIT", "81004", 101L, "SYSTEM_USER");
            insertSignature(connection, 11, "MES", "SUBMIT", "0", 101L, "SYSTEM_USER");
            insertSignature(connection, 12, "MES", "SUBMIT", "081001", 101L, "SYSTEM_USER");
            insertSignature(connection, 13, "MES", "PQC_RELEASE", "81001", 101L, "SYSTEM_USER");
            insertSignature(connection, 14, "OTHER", "SUBMIT", "81001", 101L, "SYSTEM_USER");
            insertSignature(connection, 15, "MES", "SUBMIT", "81001", 102L, "SYSTEM_USER");
            insertSignature(connection, 16, "MES", "SUBMIT", "81001", 101L, "MES_EMPLOYEE");

            insertSignature(connection, 17, "MES", "RECORD_CHANGE_REQUEST", "81001", 101L, "SYSTEM_USER");
            insertSignature(connection, 18, "MES", "RECORD_CHANGE_REQUEST", "0", 101L, "SYSTEM_USER");
            var rows = readCodes(connection, projected);
            assertEquals(BRE, rows.get(17L));
            assertNull(rows.get(18L), "整批变更没有执行编号");
            assertEquals(18, rows.size(), "The LEFT JOIN must neither remove nor multiply signature rows");
            for (long id = 1; id <= 7; id++) assertEquals(BRE, rows.get(id));
            for (long id = 8; id <= 14; id++) assertNull(rows.get(id), "No internal-ID or unrelated execution fallback");
            assertEquals(10, readCodes(connection, "SELECT * FROM (" + projected
                    + ") fact WHERE fact.business_record_code LIKE '%" + BRE + "%'").size());
            assertEquals(8, readCodes(connection, "SELECT * FROM (" + projected
                    + ") fact WHERE fact.business_record_code LIKE '%" + BRE
                    + "%' AND fact.signer_domain = 'SYSTEM_USER' AND fact.actor_id = 101").size());
        }
    }

    @Test
    void mySignaturesPreservesBreKeywordAndForcesTheLoggedInSigner() {
        var recordService = mock(SignatureGovernanceRecordService.class);
        when(recordService.getPage(any())).thenReturn(new PageResult<>(List.of(), 0L));
        var controller = new SignatureGovernanceController();
        ReflectionTestUtils.setField(controller, "signatureGovernanceRecordService", recordService);
        var request = new SignatureGovernanceRecordPageReqVO();
        request.setKeyword(BRE);
        request.setSignerUserId(999L);
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(101L);
            controller.getMySignatureRecordPage(request);
        }
        var captured = ArgumentCaptor.forClass(SignatureGovernanceRecordPageReqVO.class);
        verify(recordService).getPage(captured.capture());
        assertEquals(BRE, captured.getValue().getKeyword());
        assertEquals(101L, captured.getValue().getSignerUserId());
    }

    @Test
    void exportedBatchRecordPdfIncludesTheProjectedBreCode() throws Exception {
        var mapper = mock(SignatureGovernanceRecordMapper.class);
        var images = mock(DccElectronicSignatureImageService.class);
        var signatures = mock(ElectronicSignatureQueryService.class);
        var row = new SignatureGovernanceRecordRespVO();
        var signedAt = LocalDateTime.of(2026, 12, 25, 12, 0);
        row.setGlobalId("UNIFIED-62283");
        row.setSourceRecordId(62283L);
        row.setSourceTable("system_electronic_signature");
        row.setSourceCode("BATCH_RECORD");
        row.setSourceLabel("批记录");
        row.setBusinessRecordId(81001L);
        row.setBusinessRecordCode(BRE);
        row.setSignerUserId(101L);
        row.setSignerName("测试签署人");
        row.setActionLabel("批记录提交");
        row.setEvidenceHash("hash");
        row.setSignedAt(signedAt);
        var evidence = new ElectronicSignatureEvidenceDTO(62283L, "MES", "SUBMIT", "MES_BATCH_RECORD", "subject", "1",
                101L, "SUBMIT", "批记录提交", null, signedAt, "SERVER_CLOCK", "SESSION_PLUS_PIN",
                "hash", "hash", "SHA-256", "digest-format-v2", "P1", "VALID", null, null, null, null,
                "{\"signatureImage\":{\"state\":\"NOT_REQUIRED\"}}", null, null, null, row.getSignerName(),
                "Asia/Shanghai", null, "V2");
        var verification = new ElectronicSignatureVerificationDTO(62283L, "VALID", "hash", "hash", "hash", "hash",
                "SHA-256", "digest-format-v2", "LOCAL_DIGEST_TIME_AND_CREATION_AUDIT", "CONSISTENT", "CONSISTENT",
                "SERVER_CLOCK", "NOT_BOUND", "DEVELOPMENT_DISABLED", List.of("GXP_AUDIT_DEVELOPMENT_DISABLED"), signedAt, "V2");
        when(mapper.selectSignatureRecordByGlobalId(row.getGlobalId())).thenReturn(row);
        when(signatures.inspect(62283L)).thenReturn(new ElectronicSignatureQueryService.Inspection(evidence, verification));
        var service = new SignatureGovernanceRecordServiceImpl(mapper, images, signatures);
        try (var document = PDDocument.load(service.exportRecordPdf(row.getGlobalId()).content())) {
            String text = new PDFTextStripper().getText(document).replaceAll("\\s+", "");
            assertTrue(text.contains("业务记录：" + BRE + "/81001"));
            assertFalse(text.contains("业务记录：81001/81001"));
        }
        verifyNoInteractions(images);
    }

    private static String boundSql(String method, SignatureGovernanceRecordPageReqVO request) throws Exception {
        var configuration = new Configuration();
        String resource = "mapper/signature/governance/SignatureGovernanceRecordMapper.xml";
        try (var input = SignatureGovernanceBatchRecordProjectionTest.class.getClassLoader().getResourceAsStream(resource)) {
            new XMLMapperBuilder(input, configuration, resource, configuration.getSqlFragments()).parse();
        }
        return configuration.getMappedStatement(SignatureGovernanceRecordMapper.class.getName() + "." + method)
                .getBoundSql(Map.of("reqVO", request, "globalId", "UNIFIED-62283")).getSql().replaceAll("\\s+", " ");
    }

    private static String executionJoin(String sql) {
        return sql.substring(sql.indexOf("LEFT JOIN mes_pro_batch_record_execution batch_execution"),
                sql.indexOf("LEFT JOIN ACT_HI_PROCINST approval_process")).trim();
    }

    private static String executionCodeBranch(String sql) {
        int end = sql.indexOf(CODE_BRANCH) + CODE_BRANCH.length();
        return sql.substring(sql.lastIndexOf("WHEN ", end - CODE_BRANCH.length()), end);
    }

    private static String h2(String fragment) {
        return fragment.replace(EXECUTION_ID, "sig.snapshot_execution_id")
                .replace("b'0'", "FALSE").replace("CAST(batch_execution.id AS CHAR)", "CAST(batch_execution.id AS VARCHAR)");
    }

    private static void insertSignature(Connection connection, long id, String module, String action,
                                        String execution, long actor, String domain) throws Exception {
        try (var insert = connection.prepareStatement("INSERT INTO signature_fixture VALUES (?,183,FALSE,?,'MES_BATCH_RECORD',?,?,?,?)")) {
            insert.setLong(1, id);
            insert.setString(2, module);
            insert.setString(3, action);
            insert.setString(4, execution);
            insert.setLong(5, actor);
            insert.setString(6, domain);
            insert.executeUpdate();
        }
    }

    private static Map<Long, String> readCodes(Connection connection, String sql) throws Exception {
        var result = new LinkedHashMap<Long, String>();
        try (var statement = connection.createStatement(); var rows = statement.executeQuery(sql)) {
            while (rows.next()) {
                long id = rows.getLong("id");
                assertFalse(result.containsKey(id), "A duplicated signature would corrupt pagination and counts");
                result.put(id, rows.getString("business_record_code"));
            }
        }
        return result;
    }
}
