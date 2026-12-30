package cn.iocoder.yudao.module.dcc.controller.admin.file.vo;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class DccControlledFileRespVO {

    @io.swagger.v3.oas.annotations.media.Schema(description = "Whether this associated controlled file detail is readable by the current user")
    private Boolean canReadDetail;
    /** A fixed reference occupies one row of the same database-paged folder list. */
    private cn.iocoder.yudao.module.dcc.service.file.relations.DccRelationContracts.ReferenceListView referenceProjection;
    /** Server digest of this exact saved ordinary-attachment manifest; never a client-supplied digest. */
    private String ordinaryAttachmentManifestHash;
    private LocalDateTime delayedEffectiveTime;
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING)
    private Long delayedEffectiveSignatureId;
    private String delayedEffectiveProcessInstanceId;
    private LocalDateTime delayedEffectiveConfirmedAt;
    /** Metadata only; does not confer preview, download, or approval rights. */
    private Boolean canReadTrainingApplicationProgress = false;

    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING)
    private Long id;
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING)
    private Long tenantId;
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING)
    private Long latestControlledFileId;
    /** Daily-use pointer; may differ from latestControlledFileId while a successor awaits effectiveness. */
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING)
    private Long currentActiveControlledFileId;
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING)
    private Long projectFolderId;
    private String projectFolderName;
    /** Exact current file placement; project existence alone is not a logical storage location. */
    private boolean hasProjectStorageMapping;
    private String projectName;
    private String projectCode;
    private Boolean controlled;
    private Boolean pendingEffect;
    private Boolean executable;
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING)
    private Long masterId;
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING)
    private Long fileOwnerUserId;
    private String fileOwnerUsernameSnapshot;
    private String fileOwnerNicknameSnapshot;
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING)
    private Long fileOwnerSignatureId;
    private String fileOwnerApprovalTaskId;
    private String fileOwnerProcessInstanceId;
    private LocalDateTime fileOwnerSelectedTime;
    private Long categoryId;
    private String businessSourceType;
    private Long registrationCertificateId;
    private Long registrationCertificateVersionId;
    private Long registrationCertificateBusinessFileId;
    private Long directoryId;
    private String directoryPath;
    private String title;
    private String fileName;
    private String contentType;
    private String previewKind;
    private String previewUnavailableReason;
    private Boolean publishedArtifactAvailable;
    private Boolean stampedArtifactAvailable;
    private Boolean trainingRecordAvailable;
    private String trainingRecordFileName;
    private Boolean distributionCompleted;
    private String fileNumber;
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING)
    private Long productMasterId;
    private String productSource;
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING)
    private Long productCatalogId;
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING)
    private Long productRelationId;
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING)
    private Long productCreateRequestId;
    private String productCode;
    private String productName;
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING)
    private Long dccProjectCodeId;
    private String projectCodeRecognitionType;
    private String projectCodeRecognitionText;
    private Long projectCodeRecognizedBy;
    private LocalDateTime projectCodeRecognizedTime;
    private Long fileTypeTaxonomyId;
    private String fileTypeLevel1;
    private String fileTypeLevel2;
    private String fileTypeLevel3;
    private String fileTypeLevel4;
    private String fileTypeLevel5;
    private Boolean needTraining;
    private String processType;
    private String versionNo;
    private String revisionChangeType;
    private Integer revisionAttemptNo;
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING)
    private Long reworkPredecessorControlledFileId;
    private Long revisionSourceControlledFileId;
    private String revisionSourceVersionNo;
    private Long selectedIterationControlledFileId;
    private String selectedIterationVersionNo;
    private String sourceOriginalFileName;
    private String revisionCode;
    private Integer iterationNo;
    private Long predecessorControlledFileId;
    private Long revisionBaseActiveControlledFileId;
    private String sourceSha256;
    private String previousSourceSha256;
    private String changeDescription;
    private String currentActiveVersionNo;
    @com.fasterxml.jackson.annotation.JsonFormat(shape = com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
    private LocalDate effectiveDate;
    private String effectiveMode;
    @com.fasterxml.jackson.annotation.JsonFormat(pattern="yyyy-MM-dd HH:mm:ss")
    private LocalDateTime effectiveTime;
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING)
    private Long effectiveSignatureId;
    private String effectiveProcessInstanceId;
    private List<String> selectedDistributionDepartmentIds;
    private String remark;
    private String status;
    private Long requesterId;
    private String processInstanceId;
    private String processDefinitionKey;
    private LocalDateTime submittedTime;
    private LocalDateTime approvedTime;
    private LocalDateTime publishedTime;
    private String changeType;
    @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING)
    private Long rejectedUploadApplicationId;
    @com.fasterxml.jackson.annotation.JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime controlledTime;
    /** Original controlled import provenance, independent of historical control/effect dates. */
    private String importSource;
    private Boolean changeFormIncluded;
    private Long importedBy;
    private LocalDateTime importedTime;
    @com.fasterxml.jackson.annotation.JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime activatedTime;
    @com.fasterxml.jackson.annotation.JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime distributedTime;
    private String distributionReminderStage;
    private LocalDateTime rejectedTime;
    private LocalDateTime stampedTime;
    private Long obsoletedBy;
    private LocalDateTime obsoletedTime;
    private String obsoleteReason;
    private Long supersededByFileId;
    private String rejectReason;
    private String finalizationError;
    private Boolean checkedOut;
    private Long checkedOutBy;
    private String checkedOutByName;
    private LocalDateTime checkedOutTime;
    private String checkedOutReason;
    private Boolean canPreview;
    private Boolean canDownload;
    private Boolean canDownloadOriginal;
    /** Only the protected body viewer is available, without the project detail and history screens. */
    private Boolean folderGrantOnly;
    private Boolean canDownloadReadOnly;
    private Boolean canDownloadEditable;

    // 当前用户可从维护入口下载本人有效检出版本的 Word 和附件。
    private Boolean canDownloadCheckedOut;
    private Boolean canPrint;
    private Boolean canEditFile = Boolean.FALSE;
    private Boolean canExportApprovalHistory = Boolean.FALSE;
    private Boolean canPrintApprovalHistory = Boolean.FALSE;
    private DccControlledFileAccessExplanationRespVO accessExplanation;
    private Boolean systemRecordDownloadOpen;
    private Boolean modifying;
    private Boolean canObsolete;
    private Boolean canPublish;
    private Boolean canManualRelease;
    private DccControlledFileActionProjectionRespVO actionProjection;
    private Boolean hasPendingTrainingAcknowledgement;
    private DccExternalFileReviewRespVO externalReview;
    private List<DccControlledFileRouteSnapshotRespVO> routeSnapshots;
    private List<DccControlledFileVersionHistoryRespVO> versionHistory;
    private List<DccControlledFileDistributionStatusRespVO> distributionStatuses;
    private List<DccControlledFileTrainingStatusRespVO> trainingStatuses;
    private List<DccControlledFileSignatureSummaryRespVO> signatureSummaries;
    private List<DccControlledFileRelatedFileRespVO> relatedFiles;
    private List<DccControlledFileAttachmentRespVO> attachments;
}
