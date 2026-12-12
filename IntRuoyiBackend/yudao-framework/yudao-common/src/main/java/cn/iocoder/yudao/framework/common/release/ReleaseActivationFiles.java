package cn.iocoder.yudao.framework.common.release;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Local container files are writable only through the registered Docker/SSH release executor. */
public final class ReleaseActivationFiles {
    public static final String PROTOCOL = "intruoyi-quiescent-start-v2";
    public static final String DIRECTORY = "/yudao-server/.release";
    public static final String ENABLED = "business-enabled.json";

    private ReleaseActivationFiles() { }

    public static boolean enabled(Path directory, Path info) throws IOException {
        Path marker = directory.resolve(ENABLED);
        if (!Files.exists(marker)) return false;
        ObjectMapper mapper = new ObjectMapper();
        JsonNode value = mapper.readTree(Files.readString(marker));
        JsonNode metadata = mapper.readTree(Files.readString(info));
        if (!PROTOCOL.equals(value.path("protocol").asText())
                || !"enabled".equals(value.path("state").asText())
                || !value.path("releaseTag").asText().matches("\\d{4}(-\\d{2}){5}")
                || !value.path("releaseTag").asText().equals(metadata.path("releaseTag").asText())) {
            throw new IllegalStateException("Durable release activation identity differs from the packaged release");
        }
        return true;
    }
}
