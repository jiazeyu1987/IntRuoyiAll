package cn.iocoder.yudao.module.dcc.registrationcertificate.service.file;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Packages previously validated originals without changing their basenames or content. */
public final class RegistrationOriginalZip {
    private RegistrationOriginalZip() {
    }

    public static byte[] build(List<DccRegistrationCertificateFileDownloadResult> files) {
        if (files == null || files.isEmpty()) {
            throw new IllegalArgumentException("打包文件清单不能为空");
        }
        Map<String, Integer> counts = new HashMap<>();
        Set<String> occupied = new HashSet<>();
        for (var file : files) {
            if (file == null || file.fileName() == null || file.fileName().isEmpty() || file.bytes() == null) {
                throw new IllegalArgumentException("打包文件名或字节不能为空");
            }
            String key = key(file.fileName());
            counts.merge(key, 1, Integer::sum);
            occupied.add(key);
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(output, StandardCharsets.UTF_8)) {
            int folderIndex = 0;
            for (var file : files) {
                String path = file.fileName();
                if (counts.get(key(path)) > 1) {
                    String folder;
                    do {
                        folder = "original-" + (++folderIndex);
                    } while (occupied.contains(key(folder)));
                    occupied.add(key(folder));
                    path = folder + "/" + path;
                }
                zip.putNextEntry(new ZipEntry(path));
                zip.write(file.bytes());
                zip.closeEntry();
            }
        } catch (IOException exception) {
            throw new UncheckedIOException("原文件打包失败", exception);
        }
        return output.toByteArray();
    }

    private static String key(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    }
}
