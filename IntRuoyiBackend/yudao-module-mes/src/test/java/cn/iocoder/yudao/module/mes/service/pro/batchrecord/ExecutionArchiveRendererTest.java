package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionAttachmentDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionSignatureDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionDO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ExecutionArchiveRendererTest {

    @Test
    void pdfRenderer_usesBusinessOccurredAtAndKeepsServerSignedAt() throws Exception {
        var context = validContext();
        context.getSignatures().get(0).setSelectedSignedAt(LocalDateTime.of(2026, 5, 23, 8, 0));

        var result = new PdfExecutionArchiveRenderer().render(context);

        try (PDDocument document = PDDocument.load(result.getContent())) {
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("实际完成时间=2026-05-24 09:10:00"));
            assertFalse(text.contains("SignedAt="));
            assertFalse(text.contains("实际完成时间=2026-05-23 08:00:00"));
        }
    }

    @Test
    void pdfRenderer_usesSameSignatureTimeWithoutUsingLegacySelectedTime() throws Exception {
        var context = validContext();
        var signature = context.getSignatures().get(0);
        signature.setBusinessOccurredAt(null);
        signature.setSelectedSignedAt(LocalDateTime.of(2026, 5, 23, 8, 0));

        var result = new PdfExecutionArchiveRenderer().render(context);

        try (PDDocument document = PDDocument.load(result.getContent())) {
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("实际完成时间=2026-05-24 09:20:00 (Asia/Shanghai)"));
            assertFalse(text.contains("实际完成时间=2026-05-23 08:00:00"));
            org.junit.jupiter.api.Assertions.assertNull(signature.getBusinessOccurredAt());
            assertFalse(text.contains("SignedAt="));
        }
    }

    @Test
    void excelRenderer_usesOptionalBusinessTimeAndKeepsServerSignedAt() throws Exception {
        var context = validContext();
        var signature = context.getSignatures().get(0);
        signature.setSelectedSignedAt(LocalDateTime.of(2026, 5, 23, 8, 0));

        var completed = new ExcelExecutionArchiveRenderer().render(context);
        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(completed.getContent()))) {
            var row = workbook.getSheet("Signatures").getRow(1);
            assertTrue(row.getSheet().isColumnHidden(6));
            assertTrue(row.getSheet().isColumnHidden(8));
            assertFalse(row.getSheet().isColumnHidden(7));
            assertEquals("签署时间（北京时间） 2026-05-24 09:20:00", row.getCell(7).getCellComment().getString().getString());
            assertEquals("2026-05-24T09:10", row.getCell(7).getStringCellValue());
            assertEquals("2026-05-24T09:20", row.getCell(6).getStringCellValue());
            assertEquals("2026-05-24T09:20", row.getCell(8).getStringCellValue());
        }

        signature.setBusinessOccurredAt(null);
        var absent = new ExcelExecutionArchiveRenderer().render(context);
        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(absent.getContent()))) {
            var row = workbook.getSheet("Signatures").getRow(1);
            assertEquals("2026-05-24T09:20", row.getCell(7).getStringCellValue());
            org.junit.jupiter.api.Assertions.assertNull(signature.getBusinessOccurredAt());
            assertEquals("2026-05-24T09:20", row.getCell(6).getStringCellValue());
            assertEquals("2026-05-24T09:20", row.getCell(8).getStringCellValue());
        }
    }

    @Test
    void archiveSignatureHash_coversBusinessTimeWithoutUsingLegacySelectedTime() throws Exception {
        var signature = validContext().getSignatures().get(0);
        var service = new MesProBatchRecordExecutionArchiveServiceImpl();
        Method hash = MesProBatchRecordExecutionArchiveServiceImpl.class
                .getDeclaredMethod("sourceHashFromSignatures", List.class);
        hash.setAccessible(true);
        Object completedHash = hash.invoke(service, List.of(signature));

        signature.setBusinessOccurredAt(LocalDateTime.of(2026, 5, 23, 8, 0));
        Object changedHash = hash.invoke(service, List.of(signature));
        assertNotEquals(completedHash, changedHash);

        signature.setBusinessOccurredAt(null);
        Object absentHash = hash.invoke(service, List.of(signature));
        assertNotEquals(changedHash, absentHash);
        assertNotEquals(completedHash, absentHash);

        signature.setSelectedSignedAt(LocalDateTime.of(2026, 5, 22, 8, 0));
        assertEquals(absentHash, hash.invoke(service, List.of(signature)));
        signature.setSignedAt(signature.getSignedAt().plusSeconds(1));
        assertNotEquals(absentHash, hash.invoke(service, List.of(signature)));
    }

    @Test
    void pdfRenderer_generatesRealPdfBytesAndDigestFromRenderContext() {
        MesProBatchRecordExecutionArchiveRenderResult result = new PdfExecutionArchiveRenderer().render(validContext());

        assertEquals("application/pdf", result.getContentType());
        assertEquals("EDHR_ARCHIVE_V1", result.getRenderSourceVersion());
        assertEquals(result.getContent().length, result.getFileSize());
        assertEquals(ExecutionArchiveRendererSupport.sha256(result.getContent()), result.getSha256());
        assertTrue(result.getFileName().startsWith("EDHR-EXE_001-20260524093000"));
        assertArrayEquals("%PDF".getBytes(StandardCharsets.US_ASCII), firstBytes(result.getContent(), 4));
    }

    @Test
    void pdfRenderer_printsFormReviewSignatureMeaningInFinalArchive() throws Exception {
        MesProBatchRecordExecutionArchiveRenderContext context = validContext();
        context.setSignatures(List.of(
                MesProBatchRecordExecutionSignatureDO.builder()
                        .id(101L)
                        .executionId(11L)
                        .actorId(7L)
                        .actorName("李提交")
                        .actionType("SUBMIT")
                        .signatureMode("PASSWORD")
                        .passwordVerified(true)
                        .signedAt(LocalDateTime.of(2026, 5, 24, 9, 20))
                        .selectedTimeZone("Asia/Shanghai")
                        .recordHashSnapshot("record-hash-submit")
                        .comment("submit approved")
                        .build(),
                MesProBatchRecordExecutionSignatureDO.builder()
                        .id(102L)
                        .executionId(11L)
                        .actorId(8L)
                        .actorName("王复核")
                        .actionType("FORM_REVIEW")
                        .signatureMode("PASSWORD")
                        .passwordVerified(true)
                        .signedAt(LocalDateTime.of(2026, 5, 24, 9, 25))
                        .businessOccurredAt(LocalDateTime.of(2026, 5, 24, 9, 10))
                        .signatureDisplayAt(LocalDateTime.of(2026, 5, 24, 9, 10))
                        .signatureTimeMode("USER_SELECTED")
                        .selectedTimeZone("America/New_York")
                        .selectedTimeReason("复核签名按线下完成时间显示")
                        .selectedTimeAuditHash("cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc")
                        .signaturePurpose("审核")
                        .recordHashSnapshot("record-hash-review")
                        .comment("复核无异常")
                        .build()));

        MesProBatchRecordExecutionArchiveRenderResult result = new PdfExecutionArchiveRenderer().render(context);

        try (PDDocument document = PDDocument.load(result.getContent())) {
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("Action=FORM_REVIEW"));
            assertTrue(text.contains("Meaning=表单复核"));
            assertTrue(text.contains("Signer=王复核"));
            assertTrue(text.contains("Purpose=审核"));
            assertTrue(text.contains("实际完成时间=2026-05-24 09:20:00 (Asia/Shanghai)"));
            assertFalse(text.contains("2026-05-24 09:25:00"));
            assertTrue(text.contains("USER_SELECTED"));
            assertTrue(text.contains("BusinessTimeZone=America/New_York"));
            assertTrue(text.contains("BusinessTimeReason=复核签名按线下完成时间显示"));
            assertTrue(text.contains("BusinessTimeAuditHash=cccccccc"));
            assertTrue(text.contains("RecordHash=record-hash-review"));
            assertTrue(text.contains("实际完成时间=2026-05-24 09:10:00"));
            assertTrue(text.contains("Signer=李提交"));
            assertFalse(text.contains("Signer=7"));
            assertFalse(text.contains("Actor=8"));
        }
    }

    @Test
    void pdfRenderer_rejectsMissingOfficialSignedAtEvenWhenHistoricalTimesExist() {
        MesProBatchRecordExecutionArchiveRenderContext context = validContext();
        context.getSignatures().get(0).setSignedAt(null);

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> new PdfExecutionArchiveRenderer().render(context));

        assertTrue(ex.getMessage().contains("official signature time is required"));
    }

    @Test
    void pdfRenderer_rejectsSignatureWithoutSignerNameInsteadOfPrintingActorId() {
        MesProBatchRecordExecutionArchiveRenderContext context = validContext();
        context.setSignatures(List.of(MesProBatchRecordExecutionSignatureDO.builder()
                .id(901L)
                .executionId(11L)
                .actorId(7L)
                .actionType("SUBMIT")
                .signatureMode("PASSWORD")
                .passwordVerified(true)
                .signedAt(LocalDateTime.of(2026, 5, 24, 9, 20))
                .recordHashSnapshot("record-hash-submit")
                .build()));

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> new PdfExecutionArchiveRenderer().render(context));

        assertTrue(ex.getMessage().contains("signature signer name is required"));
    }

    @Test
    void pdfRenderer_printsAttachmentManifestInFinalArchive() throws Exception {
        MesProBatchRecordExecutionArchiveRenderContext context = validContext();
        context.setAttachmentManifestHeadHash("attachment-head-hash");
        context.setAttachments(List.of(MesProBatchRecordExecutionAttachmentDO.builder()
                .id(201L)
                .fieldKey("visualEvidence")
                .fieldPath("sheet.main.rows[1].cells[2]")
                .fieldLabel("现场图片")
                .attachmentType("IMAGE")
                .attachmentGroupKey("R1C2-IMG-1")
                .fileName("evidence.png")
                .contentType("image/png")
                .fileSize(2048L)
                .sha256("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa")
                .attachmentHash("bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb")
                .build()));

        MesProBatchRecordExecutionArchiveRenderResult result = new PdfExecutionArchiveRenderer().render(context);

        try (PDDocument document = PDDocument.load(result.getContent())) {
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("Attachment Manifest Head Hash: attachment-head-hash"));
            assertTrue(text.contains("Field=visualEvidence"));
            assertTrue(text.contains("File=evidence.png"));
            assertTrue(text.contains("ContentType=image/png"));
            assertTrue(text.contains("Size=2048"));
            assertTrue(text.contains("SHA256=aaaaaaaa"));
            assertTrue(text.contains("AttachmentHash=bbbbbbbb"));
        }
    }

    @Test
    void excelRenderer_generatesControlledWorkbookSheetsAndDigestFromRenderContext() throws Exception {
        MesProBatchRecordExecutionArchiveRenderResult result = new ExcelExecutionArchiveRenderer().render(validContext());

        assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", result.getContentType());
        assertEquals("EDHR_ARCHIVE_V1", result.getRenderSourceVersion());
        assertEquals(result.getContent().length, result.getFileSize());
        assertEquals(ExecutionArchiveRendererSupport.sha256(result.getContent()), result.getSha256());
        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(result.getContent()))) {
            assertEquals(4, workbook.getNumberOfSheets());
            assertEquals("Summary", workbook.getSheetName(0));
            assertEquals("Record", workbook.getSheetName(1));
            assertEquals("Signatures", workbook.getSheetName(2));
            assertEquals("Manifest", workbook.getSheetName(3));
            assertEquals("Execution Snapshot Hash", workbook.getSheet("Manifest").getRow(1).getCell(0).getStringCellValue());
            assertEquals("snapshot-hash", workbook.getSheet("Manifest").getRow(1).getCell(1).getStringCellValue());
            assertEquals("Cell Values Hash", workbook.getSheet("Manifest").getRow(2).getCell(0).getStringCellValue());
            assertEquals("cell-hash", workbook.getSheet("Manifest").getRow(2).getCell(1).getStringCellValue());
            assertEquals("Signature Hash", workbook.getSheet("Manifest").getRow(3).getCell(0).getStringCellValue());
            assertEquals("signature-hash", workbook.getSheet("Manifest").getRow(3).getCell(1).getStringCellValue());
            assertEquals("Approval Snapshot ID", workbook.getSheet("Manifest").getRow(4).getCell(0).getStringCellValue());
            assertEquals("77", workbook.getSheet("Manifest").getRow(4).getCell(1).getStringCellValue());
            assertEquals("Approval Snapshot Hash", workbook.getSheet("Manifest").getRow(5).getCell(0).getStringCellValue());
            assertEquals("approval-snapshot-hash", workbook.getSheet("Manifest").getRow(5).getCell(1).getStringCellValue());
            assertEquals("实际完成时间（北京时间）",
                    workbook.getSheet("Signatures").getRow(0).getCell(7).getStringCellValue());
            assertEquals("Official Signed At (Asia/Shanghai)",
                    workbook.getSheet("Signatures").getRow(0).getCell(8).getStringCellValue());
            assertEquals("Signature Time Mode", workbook.getSheet("Signatures").getRow(0).getCell(9).getStringCellValue());
            assertEquals("Business Time Zone", workbook.getSheet("Signatures").getRow(0).getCell(10).getStringCellValue());
            assertEquals("Business Time Reason", workbook.getSheet("Signatures").getRow(0).getCell(11).getStringCellValue());
            assertEquals("Business Time Audit Hash", workbook.getSheet("Signatures").getRow(0).getCell(12).getStringCellValue());
            assertEquals("2026-05-24T09:10", workbook.getSheet("Signatures").getRow(1).getCell(7).getStringCellValue());
            assertEquals("2026-05-24T09:20", workbook.getSheet("Signatures").getRow(1).getCell(8).getStringCellValue());
            assertEquals("USER_SELECTED", workbook.getSheet("Signatures").getRow(1).getCell(9).getStringCellValue());
            assertEquals("Asia/Shanghai", workbook.getSheet("Signatures").getRow(1).getCell(10).getStringCellValue());
            assertEquals("提交签名按线下完成时间显示",
                    workbook.getSheet("Signatures").getRow(1).getCell(11).getStringCellValue());
            assertEquals("dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd",
                    workbook.getSheet("Signatures").getRow(1).getCell(12).getStringCellValue());
        }
    }

    @Test
    void renderer_rejectsMissingSnapshotWithoutPlaceholderOutput() {
        MesProBatchRecordExecutionArchiveRenderContext context = validContext();
        context.setExecutionSnapshot(null);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> new PdfExecutionArchiveRenderer().render(context));

        assertEquals("EDHR archive execution snapshot is required", ex.getMessage());
    }

    @Test
    void renderer_rejectsMissingSignaturesWithoutPlaceholderOutput() {
        MesProBatchRecordExecutionArchiveRenderContext context = validContext();
        context.setSignatures(List.of());

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> new ExcelExecutionArchiveRenderer().render(context));

        assertEquals("EDHR archive signatures are required", ex.getMessage());
    }

    @Test
    void printableBatchArchiveRenderer_acceptsDatabaseTimestampSignatureRecords() {
        JSONObject layout = JSON.parseObject("""
                {"rows":{"1":{"cells":{"1":{"text":"提交人","edhrSignature":{"enabled":true,"actionType":"SUBMIT"}}}}},
                "cols":{"1":{"width":120}}}
                """);
        JSONObject form = new JSONObject();
        form.put("processName", "粗洗工序");
        form.put("batchRecordReportName", "生产记录");
        form.put("executionCode", "BRE-DB-TIME");
        form.put("submittedAt", "2026-07-22 10:08:12");
        form.put("sheetLayoutJson", layout.toJSONString());
        form.put("executionSnapshotJson", new JSONObject()
                .fluentPut("layout", layout)
                .fluentPut("fields", new JSONArray())
                .toJSONString());
        form.put("cellValuesJson", "[]");
        form.put("signatureCellMarkers", JSONArray.parseArray("""
                [{"rowIndex":1,"columnIndex":1,"enabled":true,"actionType":"SUBMIT"}]
                """));
        form.put("signatureRecords", JSONArray.parseArray("""
                [{"actionType":"FIELD_CHANGE","actorName":"瑛泰管理员",
                "signedAt":"2026-07-22 10:07:12","signatureDisplayAt":"2026-07-22 10:07:12",
                "selectedTimeZone":"Asia/Shanghai","recordHashSnapshot":"record-hash-field-change"},
                {"actionType":"SUBMIT","actorName":"瑛泰管理员",
                "signedAt":"2026-07-22 10:08:12","signatureDisplayAt":"2026-07-22 10:08:12",
                "selectedTimeZone":"Asia/Shanghai","recordHashSnapshot":"record-hash-submit"}]
                """));
        JSONObject manifest = new JSONObject();
        manifest.put("schemaVersion", "EDHR_BATCH_PRINTABLE_ARCHIVE_V1");
        manifest.put("batchCode", "BATCH-DB-TIME");
        manifest.put("routeName", "测试路线");
        manifest.put("routeCode", "RT-DB");
        manifest.put("generatedAt", "2026-07-22 10:30:00");
        manifest.put("aggregateHash", "archive-hash");
        manifest.put("bodyForms", new JSONArray().fluentAdd(form));
        manifest.put("appendixSpecialNodes", new JSONArray());
        manifest.put("dossierItems", new JSONArray());
        manifest.put("changeEvents", new JSONArray());

        byte[] bytes = MesProEdhrBatchArchivePrintablePdfRenderer.render(
                manifest.toJSONString(), "C:/Windows/Fonts/simhei.ttf", "C:/Windows/Fonts/seguisym.ttf");

        assertArrayEquals("%PDF".getBytes(StandardCharsets.US_ASCII), firstBytes(bytes, 4));
    }

    @Test
    void printableBatchArchiveRenderer_printsSignaturePurposeTimeZoneRecordHashAndReleaseNames() throws Exception {
        JSONObject layout = JSON.parseObject("""
                {"rows":{"1":{"cells":{"1":{"text":"审核人","edhrSignature":{"enabled":true,"actionType":"FORM_REVIEW"}}}}},
                "cols":{"1":{"width":180}}}
                """);
        JSONObject form = new JSONObject();
        form.put("processName", "粗洗工序");
        form.put("batchRecordReportName", "生产记录");
        form.put("executionCode", "BRE-SIGNATURE-COMPLIANCE");
        form.put("submittedAt", "2026-07-22 10:08:12");
        form.put("sheetLayoutJson", layout.toJSONString());
        form.put("executionSnapshotJson", new JSONObject()
                .fluentPut("layout", layout)
                .fluentPut("fields", new JSONArray())
                .toJSONString());
        form.put("cellValuesJson", "[]");
        form.put("signatureCellMarkers", JSONArray.parseArray("""
                [{"rowIndex":1,"columnIndex":1,"enabled":true,"actionType":"FORM_REVIEW"}]
                """));
        form.put("signatureRecords", JSONArray.parseArray("""
                [{"actionType":"FORM_REVIEW","actorName":"王复核","actorId":8,
                "signaturePurpose":"审核","recordHashSnapshot":"record-hash-review",
                "signedAt":"2026-07-22 10:08:12","signatureDisplayAt":"2026-07-22 10:08:12",
                "selectedTimeZone":"Asia/Shanghai","selectedTimeAuditHash":"time-audit-hash-review"}]
                """));
        JSONObject manifest = new JSONObject();
        manifest.put("schemaVersion", "EDHR_BATCH_PRINTABLE_ARCHIVE_V1");
        manifest.put("batchCode", "BATCH-SIGNATURE-COMPLIANCE");
        manifest.put("routeName", "测试路线");
        manifest.put("routeCode", "RT-SIGN");
        manifest.put("generatedAt", "2026-07-22 10:30:00");
        manifest.put("aggregateHash", "archive-hash");
        manifest.put("bodyForms", new JSONArray().fluentAdd(form));
        manifest.put("appendixSpecialNodes", new JSONArray());
        manifest.put("dossierItems", new JSONArray());
        manifest.put("changeEvents", new JSONArray());
        manifest.put("releaseTransactionSnapshot", new JSONObject()
                .fluentPut("releaseCode", "REL-001")
                .fluentPut("releaseStatus", "RELEASED")
                .fluentPut("lastPrecheckAt", "2026-07-22 10:40:01")
                .fluentPut("submittedBy", 101L)
                .fluentPut("submittedByName", "李提交")
                .fluentPut("submittedAt", "2026-07-22 10:41:02")
                .fluentPut("approvedBy", 102L)
                .fluentPut("approvedByName", "赵批准")
                .fluentPut("approvedAt", "2026-07-22 10:42:03")
                .fluentPut("approvalSignoffEvidenceHash", "release-signoff-hash"));

        byte[] bytes = MesProEdhrBatchArchivePrintablePdfRenderer.render(
                manifest.toJSONString(), "C:/Windows/Fonts/simhei.ttf", "C:/Windows/Fonts/seguisym.ttf");

        try (PDDocument document = PDDocument.load(bytes)) {
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("签名人=王复核"));
            assertTrue(text.contains("签署含义=审核"));
            assertTrue(text.contains("实际完成时间=2026-07-22 10:08:12 (Asia/Shanghai)"));
            assertTrue(text.contains("记录哈希="));
            assertTrue(text.contains("record-hash-review"));
            assertTrue(text.contains("时间哈希=time-audit-hash-review"));
            assertTrue(text.contains("审核人/提交人：李提交"));
            assertTrue(text.contains("批准人：赵批准"));
            assertFalse(text.contains("动作=FORM_REVIEW"));
            assertFalse(text.contains("审核人/提交人：101"));
            assertFalse(text.contains("批准人：102"));
        }
    }

    @Test
    void printableBatchArchiveRenderer_usesOfficialTimeAndStableIdForLatestSignature() throws Exception {
        JSONArray signatures = JSONArray.parseArray("""
                [{"id":102,"actionType":"SUBMIT","actorName":"同秒高ID",
                "signedAt":"2026-07-22 10:20:00","businessOccurredAt":"2026-07-21 16:35:00","selectedSignedAt":"2026-07-22 08:00:00",
                "signatureDisplayAt":"2026-07-22 08:00:00","selectedTimeZone":"America/New_York",
                "recordHashSnapshot":"record-hash-high"},
                {"id":101,"actionType":"SUBMIT","actorName":"同秒低ID",
                "signedAt":"2026-07-22 10:20:00","selectedSignedAt":"2026-07-22 08:30:00",
                "signatureDisplayAt":"2026-07-22 08:30:00","selectedTimeZone":"Europe/London",
                "recordHashSnapshot":"record-hash-low"},
                {"id":100,"actionType":"SUBMIT","actorName":"业务时间较晚",
                "signedAt":"2026-07-22 10:10:00","selectedSignedAt":"2026-07-22 14:00:00",
                "signatureDisplayAt":"2026-07-22 14:00:00","selectedTimeZone":"Asia/Tokyo",
                "recordHashSnapshot":"record-hash-earlier"}]
                """);

        byte[] bytes = MesProEdhrBatchArchivePrintablePdfRenderer.render(
                printableManifest(signatures, "SUBMIT").toJSONString(),
                "C:/Windows/Fonts/simhei.ttf", "C:/Windows/Fonts/seguisym.ttf");

        try (PDDocument document = PDDocument.load(bytes)) {
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("签名人:同秒高ID"));
            assertFalse(text.contains("签名人:同秒低ID"));
            assertTrue(text.contains("实际完成时间:2026-07-21 16:35:00 (Asia/Shanghai)"));
            assertTrue(text.contains("实际完成时间=2026-07-21 16:35:00 (Asia/Shanghai)"));
            assertFalse(text.contains("实际完成时间:2026-07-22 10:20:00"));
            assertFalse(text.contains("实际完成时间=2026-07-22 08:00:00"));
            assertFalse(text.contains("实际完成时间=2026-07-22 14:00:00"));
        }
    }

    @Test
    void printableBatchArchiveRenderer_rejectsMissingOfficialSignedAtEvenWhenHistoricalTimesExist() {
        JSONArray signatures = JSONArray.parseArray("""
                [{"id":101,"actionType":"SUBMIT","actorName":"李提交",
                "businessOccurredAt":"2026-07-21 16:35:00","selectedSignedAt":"2026-07-22 09:00:00",
                "signatureDisplayAt":"2026-07-22 09:00:00","selectedTimeZone":"Asia/Shanghai",
                "recordHashSnapshot":"record-hash-submit"}]
                """);

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> MesProEdhrBatchArchivePrintablePdfRenderer.render(
                        printableManifest(signatures, "SUBMIT").toJSONString(),
                        "C:/Windows/Fonts/simhei.ttf", "C:/Windows/Fonts/seguisym.ttf"));

        assertTrue(ex.getMessage().contains("signature time is required"));
    }

    @Test
    void printableBatchArchiveRenderer_rejectsSignatureWithoutActorNameInsteadOfPrintingUsername() {
        JSONObject layout = JSON.parseObject("""
                {"rows":{"1":{"cells":{"1":{"text":"审核人","edhrSignature":{"enabled":true,"actionType":"FORM_REVIEW"}}}}},
                "cols":{"1":{"width":180}}}
                """);
        JSONObject form = new JSONObject();
        form.put("processName", "粗洗工序");
        form.put("batchRecordReportName", "生产记录");
        form.put("executionCode", "BRE-SIGNATURE-NAME-REQUIRED");
        form.put("submittedAt", "2026-07-22 10:08:12");
        form.put("sheetLayoutJson", layout.toJSONString());
        form.put("executionSnapshotJson", new JSONObject()
                .fluentPut("layout", layout)
                .fluentPut("fields", new JSONArray())
                .toJSONString());
        form.put("cellValuesJson", "[]");
        form.put("signatureCellMarkers", JSONArray.parseArray("""
                [{"rowIndex":1,"columnIndex":1,"enabled":true,"actionType":"FORM_REVIEW"}]
                """));
        form.put("signatureRecords", JSONArray.parseArray("""
                [{"actionType":"FORM_REVIEW","actorUsernameSnapshot":"reviewer01",
                "signaturePurpose":"审核","recordHashSnapshot":"record-hash-review",
                "signedAt":"2026-07-22 10:08:12","signatureDisplayAt":"2026-07-22 10:08:12",
                "selectedTimeZone":"Asia/Shanghai","selectedTimeAuditHash":"time-audit-hash-review"}]
                """));
        JSONObject manifest = new JSONObject();
        manifest.put("schemaVersion", "EDHR_BATCH_PRINTABLE_ARCHIVE_V1");
        manifest.put("batchCode", "BATCH-SIGNATURE-NAME-REQUIRED");
        manifest.put("routeName", "测试路线");
        manifest.put("routeCode", "RT-SIGN");
        manifest.put("generatedAt", "2026-07-22 10:30:00");
        manifest.put("aggregateHash", "archive-hash");
        manifest.put("bodyForms", new JSONArray().fluentAdd(form));
        manifest.put("appendixSpecialNodes", new JSONArray());
        manifest.put("dossierItems", new JSONArray());
        manifest.put("changeEvents", new JSONArray());

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> MesProEdhrBatchArchivePrintablePdfRenderer.render(
                        manifest.toJSONString(), "C:/Windows/Fonts/simhei.ttf", "C:/Windows/Fonts/seguisym.ttf"));

        assertTrue(ex.getMessage().contains("signature actor name is required"));
    }

    @Test
    void batchArchiveReleaseManifest_resolvesReleaseActorChineseNames() throws Exception {
        AdminUserApi adminUserApi = mock(AdminUserApi.class);
        when(adminUserApi.getUserMap(Set.of(101L, 102L))).thenReturn(Map.of(
                101L, adminUser(101L, "李提交"),
                102L, adminUser(102L, "赵批准")));
        MesProEdhrBatchExecutionServiceImpl service = new MesProEdhrBatchExecutionServiceImpl();
        setPrivateField(service, "adminUserApi", adminUserApi);
        Method method = MesProEdhrBatchExecutionServiceImpl.class
                .getDeclaredMethod("toArchiveReleaseTransactionManifest", MesProEdhrReleaseTransactionDO.class);
        method.setAccessible(true);
        MesProEdhrReleaseTransactionDO transaction = MesProEdhrReleaseTransactionDO.builder()
                .id(1L)
                .releaseCode("REL-001")
                .submittedBy(101L)
                .submittedAt(LocalDateTime.of(2026, 7, 22, 10, 41, 2))
                .approvedBy(102L)
                .approvedAt(LocalDateTime.of(2026, 7, 22, 10, 42, 3))
                .approvalSignoffEvidenceHash("release-signoff-hash")
                .build();

        @SuppressWarnings("unchecked")
        Map<String, Object> manifest = (Map<String, Object>) method.invoke(service, transaction);

        assertEquals(101L, manifest.get("submittedBy"));
        assertEquals("李提交", manifest.get("submittedByName"));
        assertEquals(102L, manifest.get("approvedBy"));
        assertEquals("赵批准", manifest.get("approvedByName"));
    }

    private MesProBatchRecordExecutionArchiveRenderContext validContext() {
        JSONObject snapshot = new JSONObject();
        snapshot.put("templateName", "EDHR Template");
        snapshot.put("rows", JSONArray.parseArray("[{\"label\":\"temperature\",\"cell\":\"A1\"}]"));
        JSONArray cellValues = JSONArray.parseArray("[{\"cell\":\"A1\",\"value\":\"37.2\"}]");
        return MesProBatchRecordExecutionArchiveRenderContext.builder()
                .execution(MesProBatchRecordExecutionDO.builder()
                        .id(11L)
                        .executionCode("EXE 001")
                        .templateCode("TPL-001")
                        .templateName("EDHR Template")
                        .workOrderCode("WO-001")
                        .batchCode("BATCH-001")
                        .status(20)
                        .build())
                .executionSnapshot(snapshot)
                .cellValues(cellValues)
                .signatures(List.of(MesProBatchRecordExecutionSignatureDO.builder()
                        .id(101L)
                        .executionId(11L)
                        .actorId(7L)
                        .actorName("李提交")
                        .actionType("SUBMIT")
                        .signatureMode("PASSWORD")
                        .passwordVerified(true)
                        .signedAt(LocalDateTime.of(2026, 5, 24, 9, 20))
                        .businessOccurredAt(LocalDateTime.of(2026, 5, 24, 9, 10))
                        .signatureDisplayAt(LocalDateTime.of(2026, 5, 24, 9, 10))
                        .signatureTimeMode("USER_SELECTED")
                        .selectedTimeZone("Asia/Shanghai")
                        .selectedTimeReason("提交签名按线下完成时间显示")
                        .selectedTimeAuditHash("dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd")
                        .signaturePurpose("提交")
                        .recordHashSnapshot("record-hash-submit")
                        .comment("submit approved")
                        .build()))
                .executionSnapshotHash("snapshot-hash")
                .cellValuesHash("cell-hash")
                .signatureHash("signature-hash")
                .attachments(List.of())
                .attachmentManifestHeadHash("")
                .approvalSnapshotId(77L)
                .approvalSnapshotHash("approval-snapshot-hash")
                .generatedBy(8L)
                .generatedAt(LocalDateTime.of(2026, 5, 24, 9, 30))
                .build();
    }

    private JSONObject printableManifest(JSONArray signatureRecords, String actionType) {
        JSONObject layout = JSON.parseObject("""
                {"rows":{"1":{"cells":{"1":{"text":"提交人","edhrSignature":{"enabled":true,"actionType":"%s"}}}}},
                "cols":{"1":{"width":180}}}
                """.formatted(actionType));
        JSONObject form = new JSONObject();
        form.put("processName", "粗洗工序");
        form.put("batchRecordReportName", "生产记录");
        form.put("executionCode", "BRE-OFFICIAL-SIGNATURE-TIME");
        form.put("submittedAt", "2026-07-22 10:30:00");
        form.put("sheetLayoutJson", layout.toJSONString());
        form.put("executionSnapshotJson", new JSONObject()
                .fluentPut("layout", layout)
                .fluentPut("fields", new JSONArray())
                .toJSONString());
        form.put("cellValuesJson", "[]");
        form.put("signatureCellMarkers", new JSONArray().fluentAdd(new JSONObject()
                .fluentPut("rowIndex", 1)
                .fluentPut("columnIndex", 1)
                .fluentPut("enabled", true)
                .fluentPut("actionType", actionType)));
        form.put("signatureRecords", signatureRecords);
        return new JSONObject()
                .fluentPut("schemaVersion", "EDHR_BATCH_PRINTABLE_ARCHIVE_V1")
                .fluentPut("batchCode", "BATCH-OFFICIAL-SIGNATURE-TIME")
                .fluentPut("routeName", "测试路线")
                .fluentPut("routeCode", "RT-SIGN")
                .fluentPut("generatedAt", "2026-07-22 10:30:00")
                .fluentPut("aggregateHash", "archive-hash")
                .fluentPut("bodyForms", new JSONArray().fluentAdd(form))
                .fluentPut("appendixSpecialNodes", new JSONArray())
                .fluentPut("dossierItems", new JSONArray())
                .fluentPut("changeEvents", new JSONArray());
    }

    private byte[] firstBytes(byte[] content, int length) {
        byte[] bytes = new byte[length];
        System.arraycopy(content, 0, bytes, 0, length);
        return bytes;
    }

    private AdminUserRespDTO adminUser(Long id, String nickname) {
        return new AdminUserRespDTO()
                .setId(id)
                .setNickname(nickname);
    }

    private void setPrivateField(Object target, String fieldName, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
    }
}
