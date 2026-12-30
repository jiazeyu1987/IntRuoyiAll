package cn.iocoder.yudao.module.dcc.signature.governance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.dcc.controller.admin.signature.governance.vo.SignatureGovernanceRecordPageReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.signature.governance.vo.SignatureGovernanceRecordRespVO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileSignatureDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.signature.governance.SignatureGovernanceRecordMapper;
import cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureImageService;
import cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureImageSnapshot;
import cn.iocoder.yudao.module.dcc.signature.service.records.SignatureGovernanceRecordServiceImpl;
import cn.iocoder.yudao.module.dcc.signature.service.records.SignatureGovernanceRecordService;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureQueryService;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureVerificationDTO;
import cn.iocoder.yudao.module.signature.dal.dataobject.ElectronicSignatureRecordDO;
import cn.iocoder.yudao.module.bpm.dal.dataobject.signature.BpmApprovalSignatureRecordDO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.session.Configuration;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

class SignatureGovernanceRecordServiceTest extends BaseMockitoUnitTest {

    @Mock
    private SignatureGovernanceRecordMapper recordMapper;
    @Mock
    private DccElectronicSignatureImageService signatureImageService;
    @Mock
    private ElectronicSignatureQueryService signatureQueryService;

    @Test
    void centralSignatureQueriesParseAndScopeRegisteredSourcesToCurrentTenant() throws Exception {
        for (Class<?> type : List.of(DccControlledFileSignatureDO.class, BpmApprovalSignatureRecordDO.class,
                ElectronicSignatureRecordDO.class)) {
            TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), type);
        }
        Configuration configuration = new Configuration();
        String resource = "mapper/signature/governance/SignatureGovernanceRecordMapper.xml";
        try (var input = getClass().getClassLoader().getResourceAsStream(resource)) {
            new XMLMapperBuilder(input, configuration, resource, configuration.getSqlFragments()).parse();
        }
        SignatureGovernanceRecordPageReqVO request = new SignatureGovernanceRecordPageReqVO();
        request.setSignatureId("62283");
        request.setSignerUserId(101L);
        request.setSignedAt(new LocalDateTime[]{LocalDateTime.now().minusDays(1), LocalDateTime.now()});
        var interceptor = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
        TenantContextHolder.setTenantId(183L);
        try {
            for (String method : List.of("selectSignatureRecordPage", "selectSignatureRecordByGlobalId")) {
                String sql = configuration.getMappedStatement(SignatureGovernanceRecordMapper.class.getName() + "." + method)
                        .getBoundSql(Map.of("reqVO", request, "globalId", "UNIFIED-62283")).getSql();
                String scoped = interceptor.parserSingle(sql, null);
                assertTrue(scoped.contains("system_electronic_signature sig"));
                assertTrue(scoped.contains("sig.tenant_id = 183"));
                assertTrue(scoped.contains("LEFT JOIN ACT_HI_PROCINST approval_process"));
                assertTrue(scoped.contains("LEFT JOIN ACT_HI_TASKINST approval_task"));
                assertTrue(scoped.contains("sig.deleted = B'0'"));
                assertTrue(scoped.contains("THEN 'BATCH_RECORD'"));
                assertTrue(scoped.contains("MES_WORK_ORDER"));
                assertTrue(scoped.contains("signatureIdentity.domain"));
                if ("selectSignatureRecordPage".equals(method)) {
                    assertTrue(sql.contains("fact.signer_domain = 'SYSTEM_USER' AND fact.signer_user_id = ?"));
                    assertTrue(sql.contains("fact.signed_at < DATE_ADD(?, INTERVAL 1 SECOND)"));
                }
            }
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Test
    void reviewLedgerParsesWithTenantScopeAndPaginationForEverySearchEntry() throws Exception {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ElectronicSignatureRecordDO.class);
        Configuration configuration = new Configuration();
        String resource = "mapper/signature/governance/SignatureGovernanceRecordMapper.xml";
        try (var input = getClass().getClassLoader().getResourceAsStream(resource)) {
            new XMLMapperBuilder(input, configuration, resource, configuration.getSqlFragments()).parse();
        }
        var byId = new SignatureGovernanceRecordPageReqVO();
        byId.setSignatureId("77061");
        var byName = new SignatureGovernanceRecordPageReqVO();
        byName.setKeyword("更正后组长复核通过");
        byName.setSourceCodes(List.of("MES"));
        var tenant = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
        var pagination = new PaginationInnerInterceptor();
        Long previousTenant = TenantContextHolder.getTenantId();
        TenantContextHolder.setTenantId(183L);
        try {
            for (var request : List.of(new SignatureGovernanceRecordPageReqVO(), byId, byName)) {
                String sql = configuration.getMappedStatement(SignatureGovernanceRecordMapper.class.getName()
                                + ".selectSignatureRecordPage").getBoundSql(Map.of("reqVO", request)).getSql();
                CCJSqlParserUtil.parse(sql);
                String scoped = tenant.parserSingle(sql, null);
                assertTrue(scoped.contains("sig.tenant_id = 183"));
                assertTrue(scoped.contains("sig.deleted = B'0'"));
                String count = pagination.autoCountSql(new Page<>(1, 20), scoped);
                CCJSqlParserUtil.parse(count);
                assertTrue(count.contains("COUNT(*)"));
                assertTrue(count.contains("sig.tenant_id = 183"));
                if (request == byName) {
                    assertTrue(scoped.contains("fact.business_record_name LIKE"));
                    assertTrue(count.contains("fact.business_record_name LIKE"));
                }
            }
        } finally {
            if (previousTenant == null) TenantContextHolder.clear();
            else TenantContextHolder.setTenantId(previousTenant);
        }
    }

    @Test
    void centralQaReviewMappingUsesReviewIdentityAndReadOnlyReviewEntry() throws Exception {
        Configuration configuration = new Configuration();
        String resource = "mapper/signature/governance/SignatureGovernanceRecordMapper.xml";
        try (var input = getClass().getClassLoader().getResourceAsStream(resource)) {
            new XMLMapperBuilder(input, configuration, resource, configuration.getSqlFragments()).parse();
        }
        for (String method : List.of("selectSignatureRecordPage", "selectSignatureRecordByGlobalId")) {
            String sql = configuration.getMappedStatement(SignatureGovernanceRecordMapper.class.getName() + "." + method)
                    .getBoundSql(Map.of("reqVO", new SignatureGovernanceRecordPageReqVO(), "globalId", "UNIFIED-62283"))
                    .getSql().replaceAll("\\s+", " ");
            String unified = sql.substring(sql.indexOf("CONVERT(CONCAT('UNIFIED-', sig.id)"));
            String reviewGuard = "sig.module_code = 'MES' AND sig.subject_type = 'MES_BATCH_RECORD' "
                    + "AND NULLIF(JSON_UNQUOTE(JSON_EXTRACT(sig.canonical_content_json, '$.reviewSourceType')), 'null') = 'EDHR_NONCONFORMANCE_REVIEW' "
                    + "AND NULLIF(JSON_UNQUOTE(JSON_EXTRACT(sig.canonical_content_json, '$.reviewSourceId')), 'null') REGEXP '^[1-9][0-9]*$'";
            assertEquals(5, unified.split(java.util.regex.Pattern.quote(reviewGuard), -1).length - 1);
            assertTrue(unified.contains("THEN CAST(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(sig.canonical_content_json, '$.reviewSourceId')), 'null') AS UNSIGNED)"));
            assertTrue(unified.contains("THEN 'MesProFeedbackEdhrNonconformanceReview'"));
            assertTrue(unified.contains("sig.action_code = 'DEVIATION_INITIATION'"));
            assertTrue(unified.contains("= 'EDHR_DEVIATION' THEN 'MesProEdhrDeviationResponsibilityDetail'"));
            assertTrue(unified.contains("THEN CONCAT('/mes/pro/feedback/edhr-deviation/detail?deviationId=', "
                    + "NULLIF(JSON_UNQUOTE(JSON_EXTRACT(sig.canonical_content_json, '$.reviewSourceId')), 'null'))"));
            assertTrue(unified.contains("THEN CONCAT('/mes/pro/feedback/edhr-nonconformance-review?reviewId=', "
                    + "NULLIF(JSON_UNQUOTE(JSON_EXTRACT(sig.canonical_content_json, '$.reviewSourceId')), 'null'), '&from=signature-governance')"));
            assertTrue(unified.indexOf("'&from=signature-governance'") < unified.indexOf("'/mes/pro/feedback/edhr-signatures?executionId='"));
        }
    }

    @Test
    void centralPdfVerifiesEvidenceAndUsesOnlyFrozenImage() throws Exception {
        SignatureGovernanceRecordRespVO row = centralRecord();
        row.setBusinessOccurredAt(LocalDateTime.of(2026, 12, 23, 19, 30));
        row.setSignedAt(LocalDateTime.of(2026, 12, 24, 18, 51, 38));
        row.setSignatureImageId(701L);
        row.setSignatureImageFileId(702L);
        row.setSignatureImageVersionNo(3);
        row.setSignatureImageSha256("original-image-hash");
        inspect(row, "VALID", "CAPTURED");
        when(signatureImageService.verifySignatureSnapshot(any(DccElectronicSignatureImageSnapshot.class)))
                .thenReturn(DccElectronicSignatureImageSnapshot.builder().imageId(701L).fileId(702L)
                        .versionNo(3).sha256("original-image-hash").verifiedStatus("VALID").content(tinyPng()).build());
        var artifact = newService().exportRecordPdf("UNIFIED-62283");
        String text = extractPdfText(artifact.content());
        assertTrue(text.contains("统一电子签名记录"));
        assertTrue(text.contains("完整签署意见"));
        assertTrue(text.contains("实际完成时间（北京时间）：2026-12-23 19:30:00"));
        assertTrue(text.contains("签署时间（北京时间）：2026-12-24 18:51:38"));
        assertFalse(text.contains("签名时间：2026-12-24 18:51:38"));
        assertTrue(text.replaceAll("\\s+", "").contains("DEVELOPMENT_DISABLED"));
        assertPdfContainsImage(artifact.content());
        ArgumentCaptor<DccElectronicSignatureImageSnapshot> image = ArgumentCaptor.forClass(DccElectronicSignatureImageSnapshot.class);
        verify(signatureImageService).verifySignatureSnapshot(image.capture());
        assertEquals(702L, image.getValue().getFileId());
        assertEquals(3, image.getValue().getVersionNo());
        verify(signatureImageService, never()).requireActiveSnapshot(any());
    }

    @Test
    void centralPdfRejectsMissingFrozenImageAndInvalidEvidence() {
        var row = centralRecord();
        inspect(row, "VALID", "LEGACY_MISSING");
        var missing = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> newService().exportRecordPdf("UNIFIED-62283"));
        assertTrue(missing.getMessage().contains("缺少签署时的图片快照"));
        inspect(row, "INVALID", "NOT_REQUIRED");
        var invalid = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> newService().exportRecordPdf("UNIFIED-62283"));
        assertTrue(invalid.getMessage().contains("证据校验失败"));
        verify(signatureImageService, never()).requireActiveSnapshot(any());
        verify(signatureImageService, never()).verifySignatureSnapshot(any(DccElectronicSignatureImageSnapshot.class));
    }

    private SignatureGovernanceRecordRespVO centralRecord() {
        var row = new SignatureGovernanceRecordRespVO();
        row.setEvidenceHash("hash");
        row.setGlobalId("UNIFIED-62283");
        row.setSourceTable("system_electronic_signature");
        row.setSourceCode("BPM");
        row.setSourceLabel("审批");
        row.setSourceRecordId(62283L);
        row.setSignerUserId(101L);
        row.setSignerName("郑华");
        row.setActionLabel("审批确认");
        row.setComment("已审查当前订单生产、PQC及四类测试资料，同意本测试批次上市放行。");
        when(recordMapper.selectSignatureRecordByGlobalId("UNIFIED-62283")).thenReturn(row);
        return row;
    }

    private ElectronicSignatureVerificationDTO verification(String status) {
        return new ElectronicSignatureVerificationDTO(62283L, status, "hash", "hash", "hash", "hash",
                "SHA-256", "digest-format-v2", "LOCAL_DIGEST_TIME_AND_CREATION_AUDIT", "CONSISTENT",
                "CONSISTENT", "SERVER_CLOCK", "NOT_BOUND", "DEVELOPMENT_DISABLED", List.of("GXP_AUDIT_DEVELOPMENT_DISABLED"),
                LocalDateTime.now(), "V2");
    }

    @Test
    void pageDelegatesToUnifiedMapperAndKeepsGlobalPaginationMetadata() {
        SignatureGovernanceRecordPageReqVO reqVO = new SignatureGovernanceRecordPageReqVO();
        reqVO.setPageNo(2);
        reqVO.setPageSize(20);
        reqVO.setSourceCodes(List.of("FILE", "BATCH_RECORD", "SHOWROOM"));
        reqVO.setKeyword("BR-20260714");
        reqVO.setSignerUserId(101L);
        reqVO.setSignerKeyword("张三");
        reqVO.setActionCode("APPROVE");
        reqVO.setEvidenceHash("hash-abc");
        reqVO.setSignedAt(new LocalDateTime[] {
                LocalDateTime.of(2026, 7, 1, 0, 0),
                LocalDateTime.of(2026, 7, 14, 23, 59)
        });

        SignatureGovernanceRecordRespVO row = new SignatureGovernanceRecordRespVO();
        row.setGlobalId("UNIFIED-1001");
        row.setSourceCode("FILE");
        row.setSourceLabel("文件");
        row.setSourceTable("system_electronic_signature");
        row.setSourceRecordId(1001L);
        row.setBusinessRecordCode("DCC-001");
        row.setBusinessRecordName("受控文件");
        row.setSignerName("张三");
        row.setActionLabel("批准");
        row.setSignedAt(LocalDateTime.of(2026, 7, 14, 10, 30));

        Page<SignatureGovernanceRecordRespVO> mapperPage = new Page<>(2, 20, 3);
        mapperPage.setRecords(List.of(row));
        when(recordMapper.selectSignatureRecordPage(any(), same(reqVO))).thenReturn(mapperPage);

        SignatureGovernanceRecordServiceImpl service = newService();
        PageResult<SignatureGovernanceRecordRespVO> result = service.getPage(reqVO);

        assertEquals(3L, result.getTotal());
        assertEquals("UNIFIED-1001", result.getList().get(0).getGlobalId());
        assertEquals("文件", result.getList().get(0).getSourceLabel());
        ArgumentCaptor<IPage<SignatureGovernanceRecordRespVO>> pageCaptor = ArgumentCaptor.forClass(IPage.class);
        verify(recordMapper).selectSignatureRecordPage(pageCaptor.capture(), same(reqVO));
        assertEquals(2L, pageCaptor.getValue().getCurrent());
        assertEquals(20L, pageCaptor.getValue().getSize());
    }

    @Test
    void projectionOnlyReadsUnifiedFacts() throws Exception {
        String xml = Files.readString(Path.of(
                "src/main/resources/mapper/signature/governance/SignatureGovernanceRecordMapper.xml"));
        assertTrue(xml.contains("FROM system_electronic_signature sig"));
        assertFalse(xml.contains("UNION ALL"));
        assertTrue(xml.contains("sig.business_occurred_at"));
        assertFalse(xml.contains("dcc_controlled_file_signature"));
        assertFalse(xml.contains("mes_pro_batch_record_execution_signature"));
        assertTrue(xml.contains("signatureIdentity.displayName"));
    }

    @Test
    void nativeApprovalPdfDistinguishesTheHandwrittenAttachmentFromTheRegisteredImage() throws Exception {
        var row = centralRecord();
        inspectContent(row, "VALID", "{\"signatureImage\":{\"state\":\"NOT_REQUIRED\"},"
                + "\"delegationRound\":\"round-2\",\"handwriting\":{\"fileId\":51,\"sha256\":\"" + "a".repeat(64) + "\"}}");
        String text = extractPdfText(newService().exportRecordPdf("UNIFIED-62283").content()).replaceAll("\\s+", "");
        assertTrue(text.contains("委派轮次：round-2"));
        assertTrue(text.contains("本次手写附件编号：51"));
        assertTrue(text.contains("a".repeat(64)));
    }

    private void inspect(SignatureGovernanceRecordRespVO row, String status, String image) {
        inspectContent(row, status, "{\"signatureImage\":{\"state\":\"" + image + "\"}}");
    }

    private void inspectContent(SignatureGovernanceRecordRespVO row, String status, String content) {
        var evidence = new cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureEvidenceDTO(
                62283L, "BPM", "APPROVE", "BPM_APPROVAL_TASK", "1", "1", 101L,
                "APPROVE", "审批通过", row.getComment(), row.getSignedAt(), "SERVER_CLOCK", "SESSION_PLUS_PIN",
                "hash", "hash", "SHA-256", "digest-format-v2", "P1", "VALID", null, null, null, null,
                content, null, null, null, row.getSignerName(),
                "Asia/Shanghai", row.getBusinessOccurredAt(), "V2");
        when(signatureQueryService.inspect(62283L)).thenReturn(new ElectronicSignatureQueryService.Inspection(evidence, verification(status)));
    }

    @Test
    void singleAndMultipleRecordPdfsPreserveSymbolsAndSupplementaryCharacters() throws Exception {
        var row = centralRecord();
        String opinion = "已核对✅😀👍确认完成";
        row.setComment(opinion);
        inspect(row, "VALID", "NOT_REQUIRED");
        var service = newService();
        var single = service.exportRecordPdf("UNIFIED-62283").content();
        assertTrue(extractPdfText(single).replaceAll("\\s+", "").contains(opinion));
        var entry = new SignatureGovernanceRecordService.PdfEntry(62283L, Map.of());
        var multiple = service.exportRecordsPdf(List.of(entry, entry));
        String text = extractPdfText(multiple).replaceAll("\\s+", "");
        assertEquals(2, text.split(opinion, -1).length - 1);
        try (var document = PDDocument.load(multiple)) {
            for (var page : document.getPages()) {
                boolean embeddedSymbols = false;
                for (var name : page.getResources().getFontNames()) {
                    var font = page.getResources().getFont(name);
                    if (font.getName().contains("NotoEmoji")) {
                        assertTrue(font.isEmbedded());
                        embeddedSymbols = true;
                    }
                }
                assertTrue(embeddedSymbols);
            }
        }
    }

    @Test
    void noImageRequiredUsesTextAndLongOpinionsAreNotTruncated() throws Exception {
        var row = centralRecord();
        row.setComment("换行\n下一行\t带制表符\r\n" + "长意见".repeat(1800) + "最后一行");
        inspect(row, "VALID", "NOT_REQUIRED");
        var service = newService();
        var entry = new SignatureGovernanceRecordService.PdfEntry(62283L, Map.of("受控副本哈希", "copy-hash"));
        var bytes = service.exportRecordsPdf(List.of(entry, entry));
        try (var document = PDDocument.load(bytes)) {
            assertTrue(document.getNumberOfPages() > 2);
        }
        String text = extractPdfText(bytes).replaceAll("\\s+", "");
        assertEquals(2, text.split("最后一行", -1).length - 1);
        assertTrue(text.contains("换行下一行带制表符"));
        assertTrue(text.contains("无需签名图片"));
        assertTrue(text.contains("受控副本哈希：copy-hash"));
        org.mockito.Mockito.verifyNoInteractions(signatureImageService);
    }

    @Test
    void undecodableSnapshotAndCrossSourceIdCannotExport() {
        var row = centralRecord();
        row.setSignatureImageId(1L);
        inspect(row, "VALID", "CAPTURED");
        when(signatureImageService.verifySignatureSnapshot(any(DccElectronicSignatureImageSnapshot.class)))
                .thenReturn(DccElectronicSignatureImageSnapshot.builder().content(new byte[]{1, 2, 3}).build());
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> newService().exportRecordPdf("UNIFIED-62283"));
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> newService().exportRecordPdf("FILE-62283"));
        verify(signatureImageService, never()).requireActiveSnapshot(any());
    }

    private SignatureGovernanceRecordServiceImpl newService() {
        return new SignatureGovernanceRecordServiceImpl(recordMapper, signatureImageService, signatureQueryService);
    }

    private static void assertPdfContainsImage(byte[] pdf) throws Exception {
        try (PDDocument document = PDDocument.load(new ByteArrayInputStream(pdf))) {
            for (int pageIndex = 0; pageIndex < document.getNumberOfPages(); pageIndex++) {
                Iterator<COSName> xObjectNames = document.getPage(pageIndex).getResources().getXObjectNames().iterator();
                while (xObjectNames.hasNext()) {
                    PDXObject xObject = document.getPage(pageIndex).getResources().getXObject(xObjectNames.next());
                    if (xObject instanceof PDImageXObject) {
                        return;
                    }
                }
            }
        }
        throw new AssertionError("PDF should contain uploaded signature image XObject");
    }

    private static String extractPdfText(byte[] pdf) throws Exception {
        try (PDDocument document = PDDocument.load(new ByteArrayInputStream(pdf))) {
            return new PDFTextStripper().getText(document);
        }
    }

    private static String signatureBlockHashText(String normalizedPdfText) {
        String hashLabel = "签名图片哈希：\n";
        int hashStart = normalizedPdfText.indexOf(hashLabel);
        assertTrue(hashStart >= 0, "签名块应包含签名图片哈希标签");
        String afterHashLabel = normalizedPdfText.substring(hashStart + hashLabel.length());
        int hashEnd = afterHashLabel.indexOf("\n签名采用方式");
        assertTrue(hashEnd > 0, "签名块 Hash 后应继续展示签名采用方式");
        return afterHashLabel.substring(0, hashEnd);
    }

    private static String auditSectionText(String normalizedPdfText) {
        String auditLabel = "签名审计信息\n";
        int auditStart = normalizedPdfText.indexOf(auditLabel);
        assertTrue(auditStart >= 0, "PDF 应包含签名审计信息区域");
        return normalizedPdfText.substring(auditStart + auditLabel.length());
    }

    private static void writeSamplePdfIfRequested(byte[] pdf) throws Exception {
        String samplePath = System.getProperty("signature.pdf.sample");
        if (samplePath == null || samplePath.isBlank()) {
            return;
        }
        Path path = Path.of(samplePath);
        Files.createDirectories(path.getParent());
        Files.write(path, pdf);
    }

    private static byte[] tinyPng() throws Exception {
        BufferedImage image = new BufferedImage(24, 10, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
            graphics.setColor(Color.BLACK);
            graphics.drawLine(2, 7, 21, 3);
        } finally {
            graphics.dispose();
        }
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        ImageIO.write(image, "png", outputStream);
        return outputStream.toByteArray();
    }
}
