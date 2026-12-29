package cn.iocoder.yudao.module.infra.service.runtimecontrol.releaseworkflow;

import lombok.Data;

import java.time.Instant;

/** Durable projection of a Spug-owned test release. External SHA fields retain their native meaning. */
@Data
public class SpugTestReleaseRecord {
    private String workflowId;
    private State state;
    private long version;
    private int requestLookupAttempts;
    private String requestedBy;
    private String reason;
    private String sourceSelectionId;
    private String sourceCommit;
    private String executorContractVersion;
    private String buildRequestId;
    private Instant buildRequestCreatedAt;
    private String buildJobId;
    private String releaseTag;
    private String externalPackageSha256;
    private String externalManifestSha256;
    private String preparationStatus;
    private String preparationBindingJobId;
    private String currentStep;
    private String externalBindingBuildJobId;
    private String publishRequestId;
    private Instant publishRequestCreatedAt;
    private String publishJobId;
    private String loginRecheckJobId;
    private String errorCode;
    private String failedStage;
    private Instant createdAt;
    private Instant updatedAt;

    public enum State {
        BUILD_SUBMITTING,
        BUILD_RUNNING,
        TEST_PUBLISH_SUBMITTING,
        TEST_PUBLISH_RUNNING,
        TEST_DEPLOYED,
        FAILED,
        RECOVERY_REQUIRED;

        public boolean terminal() {
            return this == TEST_DEPLOYED || this == FAILED;
        }
    }
}
