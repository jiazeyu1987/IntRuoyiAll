package cn.iocoder.yudao.module.infra.framework.file.core.client.s3;

import java.util.Map;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;

/** Explicit binding for the TEST master file client. No change to the stored media URLs. */
final class CheckpointCredentials {
    private CheckpointCredentials() {}

    static AwsBasicCredentials resolve(Long id, S3FileClientConfig config, Map<String, String> env) {
        String target = env.get("INTRUOYI_RELEASE_CHECKPOINT_TARGET");
        if (target == null || !Long.valueOf(28L).equals(id)) {
            return AwsBasicCredentials.create(config.getAccessKey(), config.getAccessSecret());
        }
        if (!"test58".equals(target) || !"yudao".equals(config.getBucket())
                || !"http://host.docker.internal:9000".equals(config.getEndpoint())) {
            throw new IllegalStateException("TEST attachment destination mismatch");
        }
        String user = env.get("INTRUOYI_CHECKPOINT_FILES_USER");
        String secret = env.get("INTRUOYI_CHECKPOINT_FILES_SECRET");
        if (user == null || user.isBlank() || secret == null || secret.isBlank()
                || user.equals(config.getAccessKey()) || user.equals(env.get("EDHR_S3_ACCESS_KEY"))) {
            throw new IllegalStateException("Dedicated TEST attachment credentials required");
        }
        return AwsBasicCredentials.create(user, secret);
    }
}
