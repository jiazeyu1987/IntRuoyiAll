package cn.iocoder.yudao.module.bpm.approval.service.signature;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BpmHandwrittenSignatureServiceTest {
    @Test void capturesUploadByItsOwnerAndReadsTheExactStoredContent() throws Exception {
        var files = mock(FileMapper.class);
        var storage = mock(FileService.class);
        var service = new BpmHandwrittenSignatureService(files, storage);
        var path = "20261225/签名.png";
        var url = "/admin-api/infra/file/1/get/20261225/%E7%AD%BE%E5%90%8D.png";
        var output = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(2, 2,
                java.awt.image.BufferedImage.TYPE_INT_ARGB), "png", output);
        byte[] png = output.toByteArray();
        var file = FileDO.builder().id(33L).configId(1L).path(path).type("image/png").size((long) png.length).build();
        file.setCreator("42");
        when(files.selectOne(any())).thenReturn(file);
        when(storage.getFileContent(1L, path)).thenReturn(png, new byte[0]);
        var request = new MockHttpServletRequest();
        request.addHeader("User-Agent", "unit");
        var before = RequestContextHolder.getRequestAttributes();
        try {
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
            var result = service.capture(42L, url);
            assertEquals(33L, result.fileId());
            assertEquals(DigestUtil.sha256Hex(png), result.sha256());
            verify(storage).validateDirectLinkAllowed(eq(1L), eq(path), any());
            assertThrows(ServiceException.class, () -> service.capture(42L, url));
            when(files.selectOne(any())).thenReturn(null);
            assertThrows(ServiceException.class, () -> service.capture(43L, url));
            assertThrows(ServiceException.class, () -> service.capture(42L, "https://example.test/hand.png"));
            verify(storage, times(2)).getFileContent(1L, path);
        } finally {
            RequestContextHolder.setRequestAttributes(before);
        }
    }
}
