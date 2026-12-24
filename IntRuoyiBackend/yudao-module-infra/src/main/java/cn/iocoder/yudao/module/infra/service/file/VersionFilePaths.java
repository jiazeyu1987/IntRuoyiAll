package cn.iocoder.yudao.module.infra.service.file;

import java.nio.file.Path;
import java.util.Locale;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

public final class VersionFilePaths {
    private VersionFilePaths() {}

    public static void requireOrdinary(String path) {
        if (path == null) return;
        String normalized = Path.of(path.replace('\\', '/')).normalize().toString()
                .replace('\\', '/').replaceFirst("^/+", "").toLowerCase(Locale.ROOT);
        if (normalized.equals("mes/edhr-document") || normalized.startsWith("mes/edhr-document/")) {
            throw invalidParamException("请从业务版本或受控浏览访问文件");
        }
    }
}
