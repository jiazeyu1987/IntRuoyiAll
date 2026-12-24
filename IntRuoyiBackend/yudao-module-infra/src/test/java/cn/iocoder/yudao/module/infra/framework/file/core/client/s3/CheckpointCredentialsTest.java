package cn.iocoder.yudao.module.infra.framework.file.core.client.s3;

import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CheckpointCredentialsTest {
    @Test void disabledKeepsOriginalAndEnabledFailsClosed() {
        var config = new S3FileClientConfig();
        config.setBucket("yudao");
        config.setEndpoint("http://host.docker.internal:9000");
        config.setAccessKey("original");
        config.setAccessSecret("original");
        assertEquals("original", CheckpointCredentials.resolve(28L, config, Map.of()).accessKeyId());
        var incomplete = Map.of("INTRUOYI_RELEASE_CHECKPOINT_TARGET", "test58");
        assertThrows(IllegalStateException.class, () -> CheckpointCredentials.resolve(28L, config, incomplete));
        var env = Map.of("INTRUOYI_RELEASE_CHECKPOINT_TARGET", "test58",
                "INTRUOYI_CHECKPOINT_FILES_USER", "isolated-writer",
                "INTRUOYI_CHECKPOINT_FILES_SECRET", "isolated-value");
        assertEquals("isolated-writer", CheckpointCredentials.resolve(28L, config, env).accessKeyId());
        assertEquals("original", config.getAccessKey());
        config.setEndpoint("http://wrong.invalid");
        assertThrows(IllegalStateException.class, () -> CheckpointCredentials.resolve(28L, config, env));
    }
}
