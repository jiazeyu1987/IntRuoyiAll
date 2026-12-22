package cn.iocoder.yudao.module.dcc.registrationcertificate.service.file;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateFdaMaterials;
import org.apache.pdfbox.io.MemoryUsageSetting;
import org.apache.pdfbox.multipdf.PDFMergerUtility;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.function.Function;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

final class DccRegistrationCertificatePdfMerger {
    private DccRegistrationCertificatePdfMerger() {}

    static byte[] merge(DccRegistrationCertificateFdaMaterials.Selection selection,
                        Function<DccRegistrationCertificateFdaMaterials.Part, byte[]> read) {
        selection.requireComplete();
        int pages = 0;
        var merger = new PDFMergerUtility();
        try (var output = new PDDocument(MemoryUsageSetting.setupTempFileOnly());
             var buffer = new ByteArrayOutputStream()) {
            for (var part : selection.parts()) {
                byte[] bytes = read.apply(part);
                if (bytes == null || bytes.length == 0) throw invalidParamException("{} 内容为空", part.category());
                try (var source = PDDocument.load(new ByteArrayInputStream(bytes), MemoryUsageSetting.setupTempFileOnly())) {
                    if (source.isEncrypted()) throw invalidParamException("{} 已加密，无法合并", part.category());
                    if (source.getNumberOfPages() == 0) throw invalidParamException("{} 没有可合并的页面", part.category());
                    pages += source.getNumberOfPages();
                    merger.appendDocument(output, source);
                } catch (InvalidPasswordException ex) {
                    throw invalidParamException("{} 已加密，无法合并", part.category());
                } catch (ServiceException ex) {
                    throw ex;
                } catch (IOException | RuntimeException ex) {
                    var failure = invalidParamException("{} 不是可合并的 PDF 或内容已损坏", part.category());
                    failure.initCause(ex);
                    throw failure;
                }
            }
            if (output.getNumberOfPages() != pages) throw invalidParamException("合并后的页数与源文件不一致");
            output.save(buffer);
            return buffer.toByteArray();
        } catch (IOException ex) {
            var failure = invalidParamException("合并 PDF 写入失败，未扣除下载次数");
            failure.initCause(ex);
            throw failure;
        }
    }
}
