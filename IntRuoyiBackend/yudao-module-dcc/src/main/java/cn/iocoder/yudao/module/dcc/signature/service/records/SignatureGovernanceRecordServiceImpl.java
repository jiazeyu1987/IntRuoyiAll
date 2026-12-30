package cn.iocoder.yudao.module.dcc.signature.service.records;

import cn.iocoder.yudao.module.signature.service.SignatureBusinessTime;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.controller.admin.signature.governance.vo.SignatureGovernanceRecordPageReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.signature.governance.vo.SignatureGovernanceRecordRespVO;
import cn.iocoder.yudao.module.dcc.dal.mysql.signature.governance.SignatureGovernanceRecordMapper;
import cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureImageService;
import cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureImageSnapshot;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureQueryService;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.core.io.ClassPathResource;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDCIDFontType2;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.SIGNATURE_GOVERNANCE_RECORD_NOT_EXISTS;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.SIGNATURE_GOVERNANCE_RECORD_PDF_EXPORT_FAILED;

@Service
public class SignatureGovernanceRecordServiceImpl implements SignatureGovernanceRecordService {

    private static final String PDF_CONTENT_TYPE = "application/pdf";
    private static final String PDF_FONT_PATH = "fonts/LXGWWenKai-Regular.ttf";
    private static final String PDF_SYMBOL_FONT_PATH = "fonts/NotoEmoji-Regular.ttf";
    private static final DateTimeFormatter DISPLAY_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final float PDF_MARGIN = 42F;
    private static final float PDF_BODY_FONT_SIZE = 10.5F;
    private static final float PDF_TITLE_FONT_SIZE = 18F;
    private static final float PDF_LINE_GAP = 6F;
    private static final String UNIFIED_SIGNATURE_SOURCE_TABLE = "system_electronic_signature";

    private final SignatureGovernanceRecordMapper recordMapper;
    private final DccElectronicSignatureImageService signatureImageService;
    private final ElectronicSignatureQueryService signatureQueryService;

    public SignatureGovernanceRecordServiceImpl(SignatureGovernanceRecordMapper recordMapper,
                                                DccElectronicSignatureImageService signatureImageService,
                                                ElectronicSignatureQueryService signatureQueryService) {
        this.recordMapper = recordMapper;
        this.signatureImageService = signatureImageService;
        this.signatureQueryService = signatureQueryService;
    }

    @Override
    public PageResult<SignatureGovernanceRecordRespVO> getPage(SignatureGovernanceRecordPageReqVO reqVO) {
        IPage<SignatureGovernanceRecordRespVO> page = new Page<>(reqVO.getPageNo(), reqVO.getPageSize());
        IPage<SignatureGovernanceRecordRespVO> result = recordMapper.selectSignatureRecordPage(page, reqVO);
        List<SignatureGovernanceRecordRespVO> records = result.getRecords();
        return new PageResult<>(records == null ? List.of() : records, result.getTotal());
    }

    @Override
    public SignatureGovernanceRecordEvidence getEvidence(String globalId) {
        return inspect(requireRecord(globalId));
    }

    private SignatureGovernanceRecordRespVO requireRecord(String globalId) {
        requireRecordId(globalId);
        SignatureGovernanceRecordRespVO record = recordMapper.selectSignatureRecordByGlobalId(globalId);
        if (record == null || !UNIFIED_SIGNATURE_SOURCE_TABLE.equals(record.getSourceTable())
                || !globalId.equals(record.getGlobalId()) || record.getSourceRecordId() == null
                || !globalId.equals("UNIFIED-" + record.getSourceRecordId())) {
            throw exception(SIGNATURE_GOVERNANCE_RECORD_NOT_EXISTS, globalId);
        }
        return record;
    }

    private SignatureGovernanceRecordEvidence inspect(SignatureGovernanceRecordRespVO record) {
        String globalId = record.getGlobalId();
        var inspection = signatureQueryService.inspect(record.getSourceRecordId());
        var evidence = inspection.evidence();
        var verification = inspection.verification();
        if (evidence == null || verification == null
                || !Objects.equals(record.getSignedAt(), evidence.signedAt())
                || !Objects.equals(record.getBusinessOccurredAt(), evidence.businessOccurredAt())
                || !Objects.equals(record.getSignerUserId(), evidence.actorId())
                || !Objects.equals(record.getEvidenceHash(), evidence.evidenceHash())
                || !Objects.equals(record.getSourceRecordId(), evidence.id())
                || !Objects.equals(evidence.id(), verification.signatureId())
                || !Objects.equals(evidence.contentHash(), verification.storedContentHash())
                || !Objects.equals(evidence.evidenceHash(), verification.storedEvidenceHash())) {
            throw exception(SIGNATURE_GOVERNANCE_RECORD_NOT_EXISTS, globalId);
        }
        return new SignatureGovernanceRecordEvidence(globalId, record.getBusinessOccurredAt(), evidence, verification);
    }

    @Override
    public SignatureGovernanceRecordPdfArtifact exportRecordPdf(String globalId) {
        return new SignatureGovernanceRecordPdfArtifact("electronic-signature-" + globalId + ".pdf",
                PDF_CONTENT_TYPE, exportRecordsPdf(List.of(new PdfEntry(requireRecordId(globalId), java.util.Map.of()))));
    }

    private Long requireRecordId(String globalId) {
        if (globalId == null || !globalId.matches("UNIFIED-[1-9][0-9]*")) {
            throw exception(SIGNATURE_GOVERNANCE_RECORD_NOT_EXISTS, globalId);
        }
        try {
            return Long.valueOf(globalId.substring("UNIFIED-".length()));
        } catch (NumberFormatException ex) {
            throw exception(SIGNATURE_GOVERNANCE_RECORD_NOT_EXISTS, globalId);
        }
    }

    @Override
    public byte[] exportRecordsPdf(List<PdfEntry> entries) {
        if (entries.isEmpty()) {
            throw exception(SIGNATURE_GOVERNANCE_RECORD_PDF_EXPORT_FAILED, "未选择签名记录");
        }
        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PdfFonts font;
            try (var fontStream = new ClassPathResource(PDF_FONT_PATH).getInputStream();
                 var symbolStream = new ClassPathResource(PDF_SYMBOL_FONT_PATH).getInputStream()) {
                font = new PdfFonts(PDType0Font.load(document, fontStream), PDType0Font.load(document, symbolStream));
            }
            for (PdfEntry entry : entries) {
                var record = requireRecord("UNIFIED-" + entry.signatureId());
                var detail = inspect(record);
                var verification = detail.verification();
                if (!"VALID".equals(verification.verificationStatus())) {
                    throw exception(SIGNATURE_GOVERNANCE_RECORD_PDF_EXPORT_FAILED,
                            "原始电子签名证据校验失败，禁止导出：" + verification.reasonCodes());
                }
                record.setVerificationSummary("摘要校验：" + verification.digestStatus()
                        + "；时间一致性：" + verification.timeConsistencyStatus()
                        + "；可信时间：" + verification.timeTrustStatus()
                        + "；创建审计：" + verification.auditBindingStatus());
                var signatureImage = resolveSignatureImage(record, detail.evidence().imageState());
                appendRecord(document, font, entry, record, signatureImage,
                        JsonUtils.parseTree(detail.evidence().canonicalContentJson()));
            }
            document.save(outputStream);
            return outputStream.toByteArray();
        } catch (ServiceException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw exception(SIGNATURE_GOVERNANCE_RECORD_PDF_EXPORT_FAILED, ex.getMessage());
        }
    }

    private void appendRecord(PDDocument document, PdfFonts font, PdfEntry entry,
                              SignatureGovernanceRecordRespVO record,
                              DccElectronicSignatureImageSnapshot signatureImage, JsonNode content) throws IOException {
        PDPage page = new PDPage(PDRectangle.A4);
        document.addPage(page);
        float auditY;
        try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
            float y = PDRectangle.A4.getHeight() - PDF_MARGIN;
            y = writeColoredLine(contentStream, font, 26F, PDF_MARGIN, y, "电子签名",
                    new Color(84, 86, 91));
            y = writeColoredLine(contentStream, font, 11.5F, PDF_MARGIN, y - 2F,
                    "电子签名记录", new Color(74, 78, 84));
            y = writeReferenceSignatureBlock(document, contentStream, font, y - 8F, record, signatureImage);
            y = writeColoredLine(contentStream, font, 12F, PDF_MARGIN, y - 2F,
                    "签名审计信息", new Color(74, 78, 84));
            auditY = y;
        }
        // Audit fields may span multiple pages, including long frozen opinions and hashes.
        PDPage auditPage = page;
        PDPageContentStream auditStream = new PDPageContentStream(document, auditPage,
                PDPageContentStream.AppendMode.APPEND, true);
        try {
            var fields = buildPdfFields(record, signatureImage);
            if ("FILE".equals(record.getSourceCode())) {
                var signedFile = content.path("derivedSignatureEvidence");
                fields.add(field("签名含义", record.getMeaningLabel()));
                fields.add(field("文控含义编码", record.getMeaningCode()));
                fields.add(field("文件名称", signedFile.path("fileNameSnapshot").asText(null)));
                fields.add(field("签署版本", signedFile.path("versionNo").asText(null)));
            }
            if (content.hasNonNull("delegationRound")) {
                fields.add(field("委派轮次", content.path("delegationRound").asText()));
            }
            if (content.hasNonNull("handwriting")) {
                var hand = content.path("handwriting");
                fields.add(field("本次手写附件编号", hand.path("fileId").asText()));
                fields.add(field("本次手写附件摘要（SHA-256）", hand.path("sha256").asText()));
            }
            if (content.hasNonNull("assignment")) {
                var assignment = content.path("assignment");
                fields.add(field("会签指派部门编号", assignment.path("departmentId").asText()));
                for (var assignee : assignment.path("assignees")) {
                    fields.add(field("会签人编号 / 部门编号", assignee.path("userId").asText()
                            + " / " + assignee.path("departmentId").asText()));
                }
                fields.add(field("会签指派摘要", assignment.path("assignmentPayloadHash").asText()));
                fields.add(field("关联安排摘要", assignment.path("relationPayloadHash").asText()));
            }
            entry.fileFields().forEach((label, data) -> fields.add(field(label, data)));
            for (PdfField field : fields) {
                for (String line : wrapText(field.label() + "：" + field.value(), font,
                        PDF_BODY_FONT_SIZE, PDRectangle.A4.getWidth() - PDF_MARGIN * 2)) {
                    if (auditY < PDF_MARGIN + PDF_BODY_FONT_SIZE) {
                        auditStream.close();
                        auditPage = new PDPage(PDRectangle.A4);
                        document.addPage(auditPage);
                        auditStream = new PDPageContentStream(document, auditPage);
                        auditY = PDRectangle.A4.getHeight() - PDF_MARGIN;
                    }
                    auditY = writeLine(auditStream, font, PDF_BODY_FONT_SIZE, PDF_MARGIN, auditY, line);
                }
                auditY -= 2F;
            }
        } finally {
            auditStream.close();
        }
    }

    private DccElectronicSignatureImageSnapshot resolveSignatureImage(SignatureGovernanceRecordRespVO record,
                                                                      String state) {
        if ("NOT_REQUIRED".equals(state)) {
            return null;
        }
        if (!"CAPTURED".equals(state)) {
            throw exception(SIGNATURE_GOVERNANCE_RECORD_PDF_EXPORT_FAILED, "缺少签署时的图片快照");
        }
        if (record.getSignatureImageId() != null || record.getSignatureImageFileId() != null
                || StrUtil.isNotBlank(record.getSignatureImageSha256())) {
            return signatureImageService.verifySignatureSnapshot(DccElectronicSignatureImageSnapshot.builder()
                    .imageId(record.getSignatureImageId())
                    .versionNo(record.getSignatureImageVersionNo())
                    .fileId(record.getSignatureImageFileId())
                    .fileUrl(record.getSignatureImageFileUrl())
                    .contentType(record.getSignatureImageContentType())
                    .fileSize(record.getSignatureImageFileSize())
                    .sha256(record.getSignatureImageSha256())
                    .imageStatus(record.getSignatureImageStatusSnapshot())
                    .verifiedStatus(record.getSignatureImageVerifiedStatus())
                    .build());
        }
        throw exception(SIGNATURE_GOVERNANCE_RECORD_PDF_EXPORT_FAILED, "签名图片快照不完整");
    }

    private List<PdfField> buildPdfFields(SignatureGovernanceRecordRespVO record,
                                          DccElectronicSignatureImageSnapshot signatureImage) {
        List<PdfField> fields = new ArrayList<>(List.of(
                field("来源", displaySource(record)),
                field("来源表", displaySourceTable(record.getSourceTable())),
                field("来源记录编号", record.getSourceRecordId()),
                field("业务记录", value(record.getBusinessRecordCode()) + " / " + value(record.getBusinessRecordId())),
                field("业务名称", displayBusinessRecordName(record.getBusinessRecordName())),
                field("部门/岗位", value(record.getActorDeptNameSnapshot()) + " / " + value(record.getActorPostNamesSnapshot())),
                field("角色", record.getActorRoleNamesSnapshot()),
                field("证据状态", displayKnownValue(record.getEvidenceStatus())),
                field("证据哈希", record.getEvidenceHash()),
                field("详情路径", displayDetailPath(record.getDetailPath())),
                field("文件生成时间", LocalDateTime.now().format(DISPLAY_TIME_FORMATTER))
        ));
        if (signatureImage != null) {
            fields.add(field("签名图片文件编号", signatureImage.getFileId()));
            fields.add(field("签名图片版本", signatureImage.getVersionNo()));
            fields.add(field("签名图片校验", displayKnownValue(signatureImage.getVerifiedStatus())));
        }
        var completedAt = SignatureBusinessTime.completedAt(record.getBusinessOccurredAt(), record.getSignedAt());
        if (completedAt != null) {
            fields.add(field("实际完成时间（北京时间）", formatTime(completedAt)
                    + (record.getBusinessOccurredAt() == null ? "（按电子签名时间）" : "")));
        }
        if (StrUtil.isNotBlank(record.getVerificationSummary())) {
            fields.add(field("本次证据核验范围", record.getVerificationSummary()));
            fields.add(field("完整签署意见", record.getComment()));
        }
        return fields;
    }

    private float writeReferenceSignatureBlock(PDDocument document, PDPageContentStream contentStream, PdfFonts font,
                                               float y, SignatureGovernanceRecordRespVO record,
                                               DccElectronicSignatureImageSnapshot signatureImage)
            throws IOException {
        PDImageXObject image = signatureImage == null ? null : createSignatureImage(document, signatureImage.getContent());
        float blockX = PDF_MARGIN;
        float blockWidth = PDRectangle.A4.getWidth() - PDF_MARGIN * 2;
        float blockHeight = 238F;
        float blockBottom = y - blockHeight;
        contentStream.setNonStrokingColor(new Color(238, 246, 241));
        contentStream.addRect(blockX, blockBottom, blockWidth, blockHeight);
        contentStream.fill();
        contentStream.setNonStrokingColor(new Color(229, 214, 229));
        contentStream.addRect(blockX, y - 46F, blockWidth, 46F);
        contentStream.fill();
        contentStream.setStrokingColor(new Color(211, 221, 216));
        contentStream.setLineWidth(0.8F);
        contentStream.addRect(blockX, blockBottom, blockWidth, blockHeight);
        contentStream.stroke();

        drawReferenceBracket(contentStream, blockX + 26F, y - 58F, blockBottom + 26F);
        drawReferenceShield(contentStream, blockX + 22F, y - 104F);

        float contentX = blockX + 112F;
        writeColoredLine(contentStream, font, 13F, contentX, y - 58F, "签署人：",
                new Color(39, 42, 45));
        float detailX = contentX + 8F;
        writeColoredLine(contentStream, font, 16F, blockX + 58F, y - 28F, "签名",
                new Color(102, 97, 104));
        if (image != null) {
            drawSignatureImage(contentStream, image, contentX, y - 106F, 160F, 42F);
            writeColoredLine(contentStream, font, 13.5F, detailX, y - 118F,
                    "签名人：" + value(record.getSignerName()), Color.BLACK);
            writeColoredLine(contentStream, font, 12.8F, detailX, y - 138F,
                    "签名原因：" + displaySignatureReason(record), Color.BLACK);
            writeColoredLine(contentStream, font, 12.8F, detailX, y - 158F,
                    "签名时间：" + formatTime(record.getSignedAt()), Color.BLACK);
            float hashY = writeColoredLine(contentStream, font, 10.5F, contentX, y - 178F,
                    "签名图片哈希：", Color.BLACK);
            writeWrappedColoredLines(contentStream, font, 10.5F, contentX, hashY,
                    value(signatureImage.getSha256()), blockX + blockWidth - contentX - 18F, Color.BLACK);
        } else {
            writeColoredLine(contentStream, font, 11.5F, contentX, y - 90F,
                    "该签署方式无需签名图片", Color.BLACK);
            writeColoredLine(contentStream, font, 13.5F, detailX, y - 154F,
                    "签名人：" + value(record.getSignerName()), Color.BLACK);
            writeColoredLine(contentStream, font, 12.8F, detailX, y - 174F,
                    "签名原因：" + displaySignatureReason(record), Color.BLACK);
            writeColoredLine(contentStream, font, 12.8F, detailX, y - 194F,
                    "签名时间：" + formatTime(record.getSignedAt()), Color.BLACK);
        }

        float metaY = blockBottom - 18F;
        metaY = writeLine(contentStream, font, PDF_BODY_FONT_SIZE, PDF_MARGIN, metaY,
                image == null ? "签名采用方式：电子确认" : "签名采用方式：个人签名库图片");
        metaY = writeLine(contentStream, font, PDF_BODY_FONT_SIZE, PDF_MARGIN, metaY,
                "签名编号：" + value(record.getGlobalId()));
        return metaY - 10F;
    }

    private PDImageXObject createSignatureImage(PDDocument document, byte[] content) throws IOException {
        if (content == null || content.length == 0) {
            throw exception(SIGNATURE_GOVERNANCE_RECORD_PDF_EXPORT_FAILED, "签名图片内容为空");
        }
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(content));
        if (image == null) {
            throw exception(SIGNATURE_GOVERNANCE_RECORD_PDF_EXPORT_FAILED, "签名图片无法解码");
        }
        return LosslessFactory.createFromImage(document, image);
    }

    private void drawSignatureImage(PDPageContentStream contentStream, PDImageXObject image,
                                    float x, float y, float maxWidth, float maxHeight) throws IOException {
        float width = Math.max(1F, image.getWidth());
        float height = Math.max(1F, image.getHeight());
        float scale = Math.min(maxWidth / width, maxHeight / height);
        float drawWidth = Math.max(1F, width * scale);
        float drawHeight = Math.max(1F, height * scale);
        contentStream.setNonStrokingColor(Color.WHITE);
        contentStream.addRect(x - 4F, y - 4F, maxWidth + 8F, maxHeight + 8F);
        contentStream.fill();
        contentStream.drawImage(image, x, y + (maxHeight - drawHeight) / 2F, drawWidth, drawHeight);
    }

    private void drawReferenceBracket(PDPageContentStream contentStream, float x, float topY, float bottomY)
            throws IOException {
        contentStream.setStrokingColor(new Color(33, 82, 145));
        contentStream.setLineWidth(1.8F);
        contentStream.moveTo(x + 32F, topY);
        contentStream.lineTo(x + 10F, topY);
        contentStream.curveTo(x + 2F, topY, x, topY - 10F, x, topY - 22F);
        contentStream.lineTo(x, bottomY + 22F);
        contentStream.curveTo(x, bottomY + 10F, x + 2F, bottomY, x + 10F, bottomY);
        contentStream.lineTo(x + 32F, bottomY);
        contentStream.stroke();
    }

    private void drawReferenceShield(PDPageContentStream contentStream, float x, float y) throws IOException {
        contentStream.setStrokingColor(new Color(30, 59, 168));
        contentStream.setNonStrokingColor(new Color(30, 59, 168));
        contentStream.setLineWidth(2F);
        contentStream.moveTo(x, y + 36F);
        contentStream.lineTo(x + 30F, y + 36F);
        contentStream.lineTo(x + 30F, y + 10F);
        contentStream.lineTo(x + 16F, y);
        contentStream.lineTo(x, y + 10F);
        contentStream.closePath();
        contentStream.fill();
        contentStream.setNonStrokingColor(new Color(238, 246, 241));
        contentStream.addRect(x + 8F, y + 12F, 14F, 16F);
        contentStream.fill();
    }

    private float writeLine(PDPageContentStream contentStream, PdfFonts font, float fontSize,
                            float x, float y, String text) throws IOException {
        contentStream.setNonStrokingColor(Color.BLACK);
        contentStream.beginText();
        contentStream.newLineAtOffset(x, y);
        font.showText(contentStream, fontSize, text);
        contentStream.endText();
        return y - fontSize - PDF_LINE_GAP;
    }

    private float writeColoredLine(PDPageContentStream contentStream, PdfFonts font, float fontSize,
                                   float x, float y, String text, Color color) throws IOException {
        contentStream.setNonStrokingColor(color);
        contentStream.beginText();
        contentStream.newLineAtOffset(x, y);
        font.showText(contentStream, fontSize, text);
        contentStream.endText();
        return y - fontSize - PDF_LINE_GAP;
    }

    private float writeWrappedLine(PDPageContentStream contentStream, PdfFonts font, float fontSize,
                                   float x, float y, String text) throws IOException {
        float width = PDRectangle.A4.getWidth() - PDF_MARGIN * 2;
        List<String> lines = wrapText(text, font, fontSize, width);
        float cursorY = y;
        for (String line : lines) {
            cursorY = writeLine(contentStream, font, fontSize, x, cursorY, line);
        }
        return cursorY - 2F;
    }

    private float writeWrappedColoredLines(PDPageContentStream contentStream, PdfFonts font, float fontSize,
                                           float x, float y, String text, float maxWidth, Color color)
            throws IOException {
        List<String> lines = wrapText(text, font, fontSize, maxWidth);
        float cursorY = y;
        for (String line : lines) {
            cursorY = writeColoredLine(contentStream, font, fontSize, x, cursorY, line, color);
        }
        return cursorY - 2F;
    }

    private List<String> wrapText(String text, PdfFonts font, float fontSize, float maxWidth) throws IOException {
        List<String> lines = new ArrayList<>();
        String normalizedText = value(text).replace("\r\n", "\n").replace('\r', '\n').replace("\t", "    ");
        StringBuilder line = new StringBuilder();
        for (int index = 0; index < normalizedText.length();) {
            int nextIndex = normalizedText.offsetByCodePoints(index, 1);
            String next = normalizedText.substring(index, nextIndex);
            index = nextIndex;
            if ("\n".equals(next)) {
                lines.add(line.toString());
                line.setLength(0);
                continue;
            }
            String candidate = line + next;
            if (!line.isEmpty() && stringWidth(font, fontSize, candidate) > maxWidth) {
                lines.add(line.toString());
                line = new StringBuilder(next);
            } else {
                line.append(next);
            }
        }
        if (!line.isEmpty()) {
            lines.add(line.toString());
        }
        return lines;
    }

    private float stringWidth(PdfFonts font, float fontSize, String text) throws IOException {
        return font.width(text) / 1000F * fontSize;
    }

    private static PdfField field(String label, Object value) {
        return new PdfField(label, value(value));
    }

    private static String formatTime(LocalDateTime value) {
        return value == null ? "-" : value.format(DISPLAY_TIME_FORMATTER);
    }

    private static String displaySource(SignatureGovernanceRecordRespVO record) {
        return displayChinesePreferred(record.getSourceLabel(), record.getSourceCode());
    }

    private static String displaySourceTable(String sourceTable) {
        return switch (value(sourceTable)) {
            case UNIFIED_SIGNATURE_SOURCE_TABLE -> "统一电子签名记录";
            default -> "未识别来源表";
        };
    }

    private static String displayBusinessRecordName(String businessRecordName) {
        String text = value(businessRecordName);
        if ("-".equals(text)) {
            return text;
        }
        return text.replace("BPM审批", "审批")
                .replace("MES_FEEDBACK 审批", "报工审批")
                .replace("SHOWROOM", "展厅");
    }

    private static String displaySignatureReason(SignatureGovernanceRecordRespVO record) {
        String comment = displayKnownValue(record.getComment());
        String action = displayChinesePreferred(record.getActionLabel(), record.getActionCode());
        if (UNIFIED_SIGNATURE_SOURCE_TABLE.equals(record.getSourceTable())) {
            return action;
        }
        if ("-".equals(comment)) {
            return action;
        }
        if (!containsChinese(comment) && containsChinese(action)) {
            return action;
        }
        return comment;
    }

    private static String displayChinesePreferred(String label, String code) {
        String displayLabel = displayKnownValue(label);
        if (!"-".equals(displayLabel) && containsChinese(displayLabel)) {
            return displayLabel;
        }
        return displayKnownValue(code);
    }

    private static String displayDetailPath(String detailPath) {
        return "-".equals(value(detailPath)) ? "-" : "可在系统详情页查看";
    }

    private static String displayKnownValue(Object value) {
        String text = value(value);
        return switch (text) {
            case "FILE" -> "文件";
            case "BATCH_RECORD" -> "批记录";
            case "SHOWROOM" -> "展厅";
            case "BPM" -> "审批";
            case "BPM审批" -> "审批";
            case "MES_FEEDBACK" -> "报工审批";
            case "APPROVE", "APPROVED" -> "审批通过";
            case "REJECT", "REJECTED" -> "审批驳回";
            case "RETURN" -> "退回";
            case "TRANSFER" -> "转办";
            case "ADD_SIGN" -> "加签";
            case "PASSWORD_VERIFIED" -> "签名密码已验证";
            case "PASSWORD_NOT_VERIFIED" -> "签名密码未验证";
            case "VALID" -> "有效";
            case "INVALID" -> "无效";
            case "ACTIVE" -> "已启用";
            case "DISABLED" -> "已停用";
            case "UPLOADED" -> "已上传";
            default -> text;
        };
    }

    private static boolean containsChinese(String text) {
        return value(text).chars().anyMatch(character ->
                Character.UnicodeScript.of(character) == Character.UnicodeScript.HAN);
    }

    private static String value(Object value) {
        String text = Objects.toString(value, "").trim();
        return StrUtil.isBlank(text) ? "-" : text;
    }

    private record PdfField(String label, String value) {
    }

    /** Both bundled fonts form the PDF character set. Measurement and drawing use the same glyph. */
    private record PdfFonts(PDType0Font text, PDType0Font symbols) {
        private PDFont forCodePoint(int codePoint) throws IOException {
            for (PDType0Font font : List.of(text, symbols)) {
                var cmap = ((PDCIDFontType2) font.getDescendantFont()).getTrueTypeFont().getUnicodeCmapLookup();
                if (cmap.getGlyphId(codePoint) != 0) {
                    return font;
                }
            }
            throw new IOException("PDF 字体不支持字符 U+" + Integer.toHexString(codePoint).toUpperCase());
        }

        private float width(String value) throws IOException {
            float width = 0;
            for (int offset = 0; offset < value.length();) {
                int codePoint = value.codePointAt(offset);
                String character = new String(Character.toChars(codePoint));
                width += forCodePoint(codePoint).getStringWidth(character);
                offset += Character.charCount(codePoint);
            }
            return width;
        }

        private void showText(PDPageContentStream stream, float size, String value) throws IOException {
            PDFont current = null;
            StringBuilder run = new StringBuilder();
            for (int offset = 0; offset < value.length();) {
                int codePoint = value.codePointAt(offset);
                PDFont selected = forCodePoint(codePoint);
                if (current != selected && !run.isEmpty()) {
                    stream.setFont(current, size);
                    stream.showText(run.toString());
                    run.setLength(0);
                }
                current = selected;
                run.appendCodePoint(codePoint);
                offset += Character.charCount(codePoint);
            }
            if (!run.isEmpty()) {
                stream.setFont(current, size);
                stream.showText(run.toString());
            }
        }
    }
}
