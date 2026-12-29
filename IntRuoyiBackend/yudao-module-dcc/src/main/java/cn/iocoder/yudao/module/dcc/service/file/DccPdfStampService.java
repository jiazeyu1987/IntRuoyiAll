package cn.iocoder.yudao.module.dcc.service.file;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

@Component
public class DccPdfStampService {

    private static final String DEFAULT_STAMP_RESOURCE = "dcc/stamp/controlled-stamp.png";

    public byte[] obsolete(byte[] source) throws IOException {
        try (var document=PDDocument.load(source);
             var fontStream=new ClassPathResource("fonts/LXGWWenKai-Regular.ttf").getInputStream();
             var output=new ByteArrayOutputStream()) {
            if (document.getNumberOfPages()==0) throw new IOException("PDF 没有页面");
            var font=org.apache.pdfbox.pdmodel.font.PDType0Font.load(document,fontStream);
            for (var page:document.getPages()) {
                var box=page.getCropBox();
                float scale=Math.min(1f,Math.min(box.getWidth()/120,box.getHeight()/70));
                try (var stream=new org.apache.pdfbox.pdmodel.PDPageContentStream(document,page,
                        org.apache.pdfbox.pdmodel.PDPageContentStream.AppendMode.APPEND,true,true)) {
                    stream.transform(new org.apache.pdfbox.util.Matrix(scale,0,0,scale,
                            box.getLowerLeftX()+10*scale,box.getUpperRightY()-58*scale));
                    stream.setStrokingColor(java.awt.Color.RED);
                    stream.setNonStrokingColor(java.awt.Color.RED);
                    stream.setLineWidth(2);
                    stream.addRect(0,0,96,44);
                    stream.stroke();
                    stream.beginText();
                    stream.setFont(font,32);
                    stream.newLineAtOffset(16,10);
                    stream.showText("作废");
                    stream.endText();
                }
            }
            document.save(output);
            return output.toByteArray();
        }
    }

    public byte[] stamp(byte[] source) throws IOException {
        Resource stampResource = new ClassPathResource(DEFAULT_STAMP_RESOURCE);
        if (!stampResource.exists()) {
            throw new IOException("Controlled stamp resource is missing: " + DEFAULT_STAMP_RESOURCE);
        }
        try (InputStream stampInput = stampResource.getInputStream()) {
            return stamp(source, StreamUtils.copyToByteArray(stampInput));
        }
    }

    byte[] stamp(byte[] source, byte[] stampImageBytes) throws IOException {
        try (PDDocument document = PDDocument.load(source); ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            if (document.getNumberOfPages() == 0) {
                throw new IOException("PDF has no pages");
            }
            PDPage firstPage = document.getPage(0);
            PDImageXObject stampImage = PDImageXObject.createFromByteArray(document, stampImageBytes, "dcc-controlled-stamp");
            float imageWidth = 120f;
            float imageHeight = imageWidth * stampImage.getHeight() / Math.max(1f, stampImage.getWidth());
            float x = firstPage.getMediaBox().getWidth() - imageWidth - 24f;
            float y = firstPage.getMediaBox().getHeight() - imageHeight - 24f;
            try (var contentStream = new org.apache.pdfbox.pdmodel.PDPageContentStream(document, firstPage,
                    org.apache.pdfbox.pdmodel.PDPageContentStream.AppendMode.APPEND, true, true)) {
                contentStream.drawImage(stampImage, x, y, imageWidth, imageHeight);
            }
            document.save(outputStream);
            return outputStream.toByteArray();
        }
    }
}
