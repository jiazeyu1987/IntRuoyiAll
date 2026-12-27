package cn.iocoder.yudao.module.dcc.service.file;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import java.util.Locale;
import java.util.regex.Pattern;

/** Only manually entered fields are normalized. The uploaded basename is opaque. */
final class DccControlledImportIdentity {
    private static final Pattern SLASH = Pattern.compile("(?U)\\s*[/∕／⁄]\\s*");
    private static final Pattern EDGES = Pattern.compile("(?U)^\\s+|\\s+$");

    private DccControlledImportIdentity() {}

    static String normalize(String value) {
        if (value == null) return null;
        return SLASH.matcher(EDGES.matcher(value).replaceAll("")).replaceAll("/").toUpperCase(Locale.ROOT);
    }

    // The other columns of the unique index cover tenant, project, type and normalized number.
    static String variant(String version, String originalName) {
        return DigestUtil.sha256Hex(version + "\n" + originalName);
    }

    static boolean matches(DccControlledFileDO row, String number, String version, String name) {
        return name.equals(row.getSourceOriginalFileName())
                && number.equals(normalize(row.getFileNumber()))
                && version.equals(normalize(row.getVersionNo()));
    }
}
