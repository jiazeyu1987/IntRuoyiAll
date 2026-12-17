package cn.iocoder.yudao.module.infra.controller.admin.runtimecontrol.vo;

import cn.iocoder.yudao.module.infra.service.runtimecontrol.releaseworkflow.SpugTestReleaseRecord;
import lombok.Data;

import java.time.Instant;

@Data
public class SpugTestReleaseRespVO {
    private String workflowId;
    private String state;
    private long version;
    private String releaseTag;
    private String sourceCommit;
    private String executorContractVersion;
    private String buildRequestId;
    private String buildJobId;
    private String publishRequestId;
    private String publishJobId;
    private String externalPackageSha256;
    private String externalManifestSha256;
    private String preparationStatus;
    private String externalBindingBuildJobId;
    private String currentStep;
    private String errorCode;
    private String failedStage;
    private Instant createdAt;
    private Instant updatedAt;

    public static SpugTestReleaseRespVO from(SpugTestReleaseRecord record) {
        SpugTestReleaseRespVO result = new SpugTestReleaseRespVO();
        result.workflowId = record.getWorkflowId();
        result.state = record.getState().name();
        result.version = record.getVersion();
        result.releaseTag = record.getReleaseTag();
        result.sourceCommit = record.getSourceCommit();
        result.executorContractVersion = record.getExecutorContractVersion();
        result.buildRequestId = record.getBuildRequestId();
        result.buildJobId = record.getBuildJobId();
        result.publishRequestId = record.getPublishRequestId();
        result.publishJobId = record.getPublishJobId();
        result.externalPackageSha256 = record.getExternalPackageSha256();
        result.externalManifestSha256 = record.getExternalManifestSha256();
        result.preparationStatus = record.getPreparationStatus();
        result.externalBindingBuildJobId = record.getExternalBindingBuildJobId();
        result.currentStep = record.getCurrentStep();
        result.errorCode = record.getErrorCode();
        result.failedStage = record.getFailedStage();
        result.createdAt = record.getCreatedAt();
        result.updatedAt = record.getUpdatedAt();
        return result;
    }
}
