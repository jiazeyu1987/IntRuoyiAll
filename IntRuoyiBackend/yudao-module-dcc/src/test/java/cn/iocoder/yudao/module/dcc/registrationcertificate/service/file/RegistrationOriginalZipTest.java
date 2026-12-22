package cn.iocoder.yudao.module.dcc.registrationcertificate.service.file;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RegistrationOriginalZipTest {
    @Test
    void preservesNamesAndBytesAndSeparatesWindowsCollisions() throws Exception {
        List<DccRegistrationCertificateFileDownloadResult> files = List.of(
                item("中文 空格%+.PDF", 1), item("café.docX", 2), item("same.txt", 3),
                item("SAME.TXT", 4), item("same.txt", 5), item("original-1", 6),
                item("é.txt", 7), item("e\u0301.txt", 8));
        List<String> names = new ArrayList<>();
        List<byte[]> content = new ArrayList<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(RegistrationOriginalZip.build(files)), StandardCharsets.UTF_8)) {
            var entry = zip.getNextEntry();
            while (entry != null) {
                names.add(entry.getName());
                content.add(zip.readAllBytes());
                entry = zip.getNextEntry();
            }
        }
        assertEquals(files.size(), names.size());
        for (int i = 0; i < files.size(); i++) {
            assertEquals(files.get(i).fileName(), names.get(i).substring(names.get(i).lastIndexOf('/') + 1));
            assertArrayEquals(files.get(i).bytes(), content.get(i));
        }
        var keys = names.stream().map(name -> name.replace('\\', '/').toLowerCase(java.util.Locale.ROOT)).toList();
        assertEquals(keys.size(), keys.stream().distinct().count());
    }

    @Test
    void rejectsEmptyOrInvalidInput() {
        assertThrows(IllegalArgumentException.class, () -> RegistrationOriginalZip.build(List.of()));
        assertThrows(IllegalArgumentException.class, () -> RegistrationOriginalZip.build(null));
        assertThrows(IllegalArgumentException.class, () -> RegistrationOriginalZip.build(java.util.Arrays.asList((DccRegistrationCertificateFileDownloadResult) null)));
        assertThrows(IllegalArgumentException.class, () -> RegistrationOriginalZip.build(List.of(
                new DccRegistrationCertificateFileDownloadResult("x", null, null, null, null))));
    }

    private static DccRegistrationCertificateFileDownloadResult item(String name, int value) {
        return new DccRegistrationCertificateFileDownloadResult(name, "application/octet-stream", new byte[]{(byte) value, 0, (byte) 255}, null, null);
    }
}
