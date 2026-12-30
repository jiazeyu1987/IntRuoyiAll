package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.module.dcc.dal.mysql.signature.governance.SignatureGovernanceRecordMapper;
import cn.iocoder.yudao.module.dcc.signature.service.records.SignatureGovernanceRecordServiceImpl;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureQueryService;
import cn.iocoder.yudao.module.signature.dal.dataobject.ElectronicSignatureRecordDO;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;

import static org.junit.jupiter.api.Assertions.*;

/** Run the actual governance mapper, evidence checks and both PDF exports in the isolated DCC database. */
final class DccSignedPdfAssertions {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-ddHH:mm:ss");
    private final SignatureGovernanceRecordMapper records;
    final SignatureGovernanceRecordServiceImpl service;

    DccSignedPdfAssertions(JdbcTemplate jdbc, SqlSessionTemplate session, DccElectronicSignatureImageService images,
                           ElectronicSignatureQueryService query) throws IOException {
        jdbc.execute("CREATE TABLE mes_pro_batch_record_execution(id BIGINT, tenant_id BIGINT, deleted BOOLEAN, execution_code VARCHAR)");
        jdbc.execute("CREATE TABLE ACT_HI_PROCINST(TENANT_ID_ VARCHAR, PROC_INST_ID_ VARCHAR, NAME_ VARCHAR)");
        jdbc.execute("CREATE TABLE ACT_HI_TASKINST(TENANT_ID_ VARCHAR, PROC_INST_ID_ VARCHAR, ID_ VARCHAR, NAME_ VARCHAR)");
        String resource = "/mapper/signature/governance/SignatureGovernanceRecordMapper.xml";
        var config = session.getConfiguration();
        try (var stream = getClass().getResourceAsStream(resource)) {
            assertNotNull(stream);
            // Only translate MySQL syntax. Keep the production SELECT, joins and JSON paths.
            String xml = new String(stream.readAllBytes(), StandardCharsets.UTF_8)
                    .replace("CONVERT(", "(").replace(" USING utf8mb4)", ")")
                    .replace("JSON_VALID(JSON_UNQUOTE(JSON_EXTRACT(sig.canonical_content_json, '$.reviewSourceName')))",
                            "(JSON_UNQUOTE(JSON_EXTRACT(sig.canonical_content_json, '$.reviewSourceName')) IS JSON)")
                    .replace("JSON_EXTRACT(", "DCC_SIG_JSON_EXTRACT(")
                    .replace("JSON_UNQUOTE(", "DCC_SIG_JSON_UNQUOTE(")
                    .replace(" AS UNSIGNED", " AS BIGINT").replace(" AS BINARY)", " AS VARBINARY)")
                    .replace(" AS CHAR)", " AS VARCHAR)").replace("b'0'", "FALSE");
            new XMLMapperBuilder(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), config, resource,
                    config.getSqlFragments()).parse();
        }
        records = session.getMapper(SignatureGovernanceRecordMapper.class);
        service = new SignatureGovernanceRecordServiceImpl(records, images, query);
    }

    static byte[] png() throws IOException {
        var image = new BufferedImage(48, 16, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < image.getWidth(); i++) {
            image.setRGB(i, i % image.getHeight(), 0xff123456);
        }
        var out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "png", out));
        return out.toByteArray();
    }

    void verify(ElectronicSignatureRecordDO signature, DccElectronicSignatureManagementServiceImpl dcc) {
        String id = "UNIFIED-" + signature.getId();
        var row = records.selectSignatureRecordByGlobalId(id);
        assertNotNull(row);
        var facts = cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(signature.getCanonicalContentJson());
        assertEquals(signature.getActionCode(), row.getActionCode());
        assertEquals(facts.path("meaningCode").asText(), row.getMeaningCode());
        assertEquals(facts.path("fileSigner").path("meaningLabel").asText(), row.getMeaningLabel());
        assertEquals("SOP-01", row.getBusinessRecordCode());
        assertEquals("原审批文件", row.getBusinessRecordName());
        assertEquals(signature.getBusinessOccurredAt(), row.getBusinessOccurredAt());
        assertEquals(signature.getSignedAt(), row.getSignedAt());
        var file = dcc.exportSignatureEvidence(20L);
        assertTrue(file.fileName().contains("SOP-01"));
        assertDocument(file.bytes(), signature, row.getMeaningCode());
        assertDocument(service.exportRecordPdf(id).content(), signature, row.getMeaningCode());
    }

    private static void assertDocument(byte[] bytes, ElectronicSignatureRecordDO signature, String meaningCode) {
        try (var pdf = PDDocument.load(bytes)) {
            String text = new PDFTextStripper().getText(pdf).replaceAll("\\s+", "");
            assertTrue(text.contains("真实编制人"), text);
            assertTrue(text.contains("文控含义编码：" + meaningCode), text);
            assertTrue(text.contains("签署版本：B/1"), text);
            assertTrue(text.contains("SOP-01") && text.contains("原审批文件") && text.contains("signed-source.pdf"), text);
            assertFalse(text.contains("CHANGED") || text.contains("改名后文件"), text);
            assertTrue(text.contains("签名时间：" + signature.getSignedAt().format(TIME)), text);
            var completed = signature.getBusinessOccurredAt() != null
                    ? signature.getBusinessOccurredAt() : signature.getSignedAt();
            assertTrue(text.contains("实际完成时间（北京时间）：" + completed.format(TIME)), text);
            assertEquals(signature.getBusinessOccurredAt() == null, text.contains("按电子签名时间"), text);
            assertTrue(pdf.getPage(0).getResources().getXObjectNames().iterator().hasNext());
        } catch (IOException ex) {
            throw new AssertionError("无法解析签名证明", ex);
        }
    }
}
