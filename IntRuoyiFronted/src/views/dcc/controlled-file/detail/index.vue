<template>
  <DistributionReadPanel v-if="distributionReadMode" :file-id="controlledFileId"
    :query="route.query" :context-key="route.fullPath" />
  <ContentWrap class="dcc-detail-surface" v-else-if="accessExplanationError && !fileDetail">
    <el-alert data-testid="dcc-detail-read-error" :title="accessExplanationError"
      type="error" :closable="false" show-icon />
  </ContentWrap>
  <ContentWrap v-else-if="!fileDetail || !isWorkingBrowserDetailCurrent"
    class="dcc-detail-surface" data-testid="dcc-detail-loading" aria-busy="true">
    <p role="status">正在加载受控文件详情，请稍候。</p>
    <el-skeleton :rows="6" animated />
  </ContentWrap>
  <ContentWrap class="dcc-detail-surface" v-else-if="viewerMode">
    <div class="detail-viewer-page">
      <div class="detail-viewer-page__toolbar">
        <el-button @click="closeViewerMode">
          <Icon icon="ep:back" class="mr-5px" />
          返回
        </el-button>
        <el-button v-if="!applicationViewMode" data-testid="dcc-viewer-trace-entry" :disabled="!isWorkingBrowserDetailCurrent || !!viewerIdentityError" @click="openViewerTraceability">查看详情</el-button>
        <strong v-if="applicationViewMode">本次申请详情</strong>
        <el-button v-if="applicationViewMode && detailReadSelectionState.selection?.bpmRound"
          @click="openBpmDetail(detailReadSelectionState.selection!.bpmRound!)">查看本次流程</el-button>
        <el-button v-if="canWithdraw" data-testid="dcc-withdraw-application" type="danger" plain
          :loading="withdrawLoading" @click="handleWithdraw">撤回申请</el-button>
        <el-button v-if="canWithdrawSelectedObsolete" type="danger" plain
          :loading="obsoleteCancelLoading" @click="cancelActiveObsoleteAction">撤回本次作废申请</el-button>
      </div>
      <el-alert
        v-if="fileDetail && isWorkingBrowserDetailCurrent && viewerIdentityError"
        :title="viewerIdentityError" type="error" :closable="false" show-icon />
      <template v-if="fileDetail && isWorkingBrowserDetailCurrent && !viewerIdentityError">
        <div class="detail-viewer-page__identity" data-testid="dcc-content-version-identity">
          <div class="text-20px font-700">{{ fileDetail.fileName }}</div>
          <span>文件编号：{{ fileDetail.fileNumber || '未记录' }}</span>
          <span>版本：{{ ['WORKING', 'DRAFT'].includes(fileDetail.status) ? '草稿' : getDccVersionDisplayText(fileDetail.versionNo) }}</span>
          <el-tag :type="getDetailStatusTagType(fileDetail.status)">{{ getDetailStatusLabel(fileDetail.status) }}</el-tag>
        </div>
        <el-alert v-if="applicationViewMode && fileDetail.status === 'WITHDRAWN'" type="warning" :closable="false"
          :title="`本次申请已撤回：${fileDetail.rejectReason || '请查看本次流程记录'}。重新提交将从所属部门主管审核开始，重新指派并完整会签。`" />
        <el-button v-if="applicationViewMode && detailReadSelectionState.selection?.applicationType === 'OBSOLETE' && !activeObsoleteAction && canSubmitObsoleteAction"
          type="primary" @click="openObsoleteDialog">核对并重新发起本文件作废申请</el-button>
        <DetailObsoleteApplication v-if="applicationViewMode" v-model="obsoleteDialog.visible" :file="fileDetail"
          :allowed="canSubmitObsoleteAction" @submitted="reloadAll" />
        <DetailApplicationHistory v-if="applicationViewMode && hasRelationApplicationContext"
          :key="relationApplicationContextKey" :file-id="fileDetail.id" :expected-version-no="fileDetail.versionNo"
          :read-authority="readDetailAuthority" :body-read-context="detailReadSelectionState.selection?.bodyReadContext"
          :primary-application-type="detailReadSelectionState.selection?.applicationType"
          :primary-bpm-round="applicationRoundSelection.primaryBpmRound" :context-key="applicationRoundContextKey"
          :context-error="applicationRoundSelection.blockedReason" :lock-primary-round="applicationRoundSelection.lockPrimaryRound" show-node-records
          @selection-change="onApplicationSelectionChange" />
        <template v-if="applicationViewMode && !fileChangesLocked && (fileDetail.status === 'WITHDRAWN' || rejectedUploadRestartOnly) && isCurrentFileRequester && fileDetail.canEditFile === true && !fileDetail.supersededByFileId">
          <el-button v-if="fileDetail.changeType !== 'REVISION'" type="primary"
            :loading="applicationRestartLoading" @click="restartCurrentApplication()">修改并重新发起上传申请</el-button>
          <template v-else>
            <el-button type="primary" :loading="applicationRestartLoading" @click="restartCurrentApplication('PARTIAL')">修改并发起局部变更</el-button>
            <el-button type="primary" :loading="applicationRestartLoading" @click="restartCurrentApplication('REPLACEMENT')">修改并发起换版变更</el-button>
          </template>
        </template>
        <section class="detail-viewer-page__body" data-testid="dcc-controlled-preview-file-pane">
          <el-alert v-if="!fileDetail.canPreview && fileDetail.previewUnavailableReason"
            :title="fileDetail.previewUnavailableReason" type="info" :closable="false" show-icon />
          <ReviewDocumentPreview
            v-if="fileDetail.canPreview && detailBodyPreviewState.source"
            :controlled-file-id="controlledFileId" :source="detailBodyPreviewState.source"
            :file="fileDetail" :context="detailBodyPreviewState.context" :context-error="detailBodyPreviewState.error"
          />
        </section>
      </template>
    </div>
  </ContentWrap>
  <template v-else>
    <section v-if="useControlledDetailLayout" class="controlled-detail-layout" data-testid="dcc-controlled-detail-layout">
      <section class="controlled-detail-header">
        <div class="controlled-detail-header__main">
          <div class="controlled-detail-header__identity">
            <h1>{{ isWorkingBrowserDetailCurrent ? fileDetail?.fileName || fileDetail?.title || '受控文件详情' : '受控文件详情' }}</h1>
            <el-tag v-if="fileDetail && isWorkingBrowserDetailCurrent" :type="getDetailStatusTagType(fileDetail.status)">{{ getDetailStatusLabel(fileDetail.status) }}</el-tag>
          </div>
          <div v-if="fileDetail && isWorkingBrowserDetailCurrent" class="controlled-detail-header__facts">
            <span>文件编号 <strong>{{ fileDetail.fileNumber || '未记录' }}</strong></span>
            <span>查看版本 <strong>{{ getDccVersionDisplayText(fileDetail.versionNo) }}</strong>
              <em v-if="isViewedControlledVersionCurrent">当前受控版本</em></span>
            <span v-if="!isViewedControlledVersionCurrent && fileDetail.currentActiveVersionNo">当前受控版本 <strong>{{ getDccVersionDisplayText(fileDetail.currentActiveVersionNo) }}</strong></span>
            <span>{{ effectiveFacts(fileDetail).effectiveLabel }} <strong>{{ effectiveFacts(fileDetail).effectiveText }}</strong></span>
            <span>日常启用时间 <strong>{{ effectiveFacts(fileDetail).activatedText }}</strong></span>
          </div>
        </div>
        <div class="controlled-detail-header__actions">
          <el-button @click="closeViewerMode"><Icon icon="ep:back" class="mr-5px" />返回</el-button>
          <el-button v-if="canWithdraw" data-testid="dcc-withdraw-application" type="danger" plain
            :loading="withdrawLoading" @click="handleWithdraw">撤回申请</el-button>
          <el-button v-if="canUploadApplicantTrainingRecord" data-testid="dcc-detail-upload-training-record"
            type="primary" :loading="applicantTrainingRecordDialog.submitting"
            @click="openApplicantTrainingRecordDialog">
            <Icon icon="ep:upload" class="mr-5px" />上传培训记录
          </el-button>
          <el-dropdown trigger="click" :disabled="!fileDetail || !isWorkingBrowserDetailCurrent || !!viewerIdentityError">
            <el-button :disabled="!fileDetail || !isWorkingBrowserDetailCurrent || !!viewerIdentityError">更多<Icon icon="ep:arrow-down" class="ml-4px" /></el-button>
            <template #dropdown><el-dropdown-menu class="controlled-detail-menu">
              <el-dropdown-item :disabled="!canReadDistributionReceipts" @click="openDistributionReceipts">发送与签收</el-dropdown-item>
              <el-dropdown-item :disabled="!detailActionState.canPreview" @click="openPreview">预览受控文件</el-dropdown-item>
              <el-dropdown-item :disabled="!(checkoutDownloadAllowed || controlledDownloadAllowed) || controlledDownloadLoading" @click="handleDetailMoreCommand('download-body')">
                <div>下载正文<small v-if="!(checkoutDownloadAllowed || controlledDownloadAllowed)" class="controlled-detail-menu-reason">{{ formatDownloadDeniedReason(fileDetail?.accessExplanation?.downloadDeniedReason) }}</small></div>
              </el-dropdown-item>
              <el-dropdown-item :disabled="!canOpenBpmDetail" @click="handleDetailMoreCommand('bpm-detail')">BPM 详情</el-dropdown-item>
              <el-dropdown-item :disabled="!canEditMetadata" @click="handleDetailMoreCommand('edit-metadata')">修改基础信息</el-dropdown-item>
              <el-dropdown-item :disabled="!approvalHistoryExportAllowed" @click="handleDetailMoreCommand('export-process-word')">流程导出 Word</el-dropdown-item>
              <el-dropdown-item v-if="showDetailManagementActions && canSubmitObsoleteAction" @click="openObsoleteDialog">作废申请</el-dropdown-item>
              <el-dropdown-item v-if="showDetailManagementActions && detailActionState.canRetryFinalization && canRetryStampPermission" :disabled="detailDangerActionLoading" @click="handleDetailDangerCommand('retry-stamp')">重试生效</el-dropdown-item>
              <el-dropdown-item v-if="showDetailManagementActions && canDeleteWithdrawnFlow" :disabled="detailDangerActionLoading" @click="handleDetailDangerCommand('delete-withdrawn-flow')">删除流程</el-dropdown-item>
              <el-dropdown-item v-if="showDetailManagementActions && canResubmitWithdrawnFlow" :disabled="detailDangerActionLoading" @click="handleDetailDangerCommand('resubmit-withdrawn-flow')">重新提交</el-dropdown-item>
            </el-dropdown-menu></template>
          </el-dropdown>
          <el-button data-testid="dcc-detail-working-browser" :disabled="!fileDetail || !isWorkingBrowserDetailCurrent || !!viewerIdentityError" @click="openWorkingFileInBrowser">更多操作</el-button>
        </div>
        <el-tabs v-model="controlledDetailTab" class="controlled-detail-tabs">
          <el-tab-pane label="概览" name="overview" />
          <el-tab-pane label="版本与生效" name="version" />
          <el-tab-pane label="审批与追溯" name="approval" />
          <el-tab-pane label="分发与培训" name="distribution" />
        </el-tabs>
      </section>
      <el-alert v-if="fileDetail && isWorkingBrowserDetailCurrent && viewerIdentityError" :title="viewerIdentityError" type="error" :closable="false" />
      <template v-if="fileDetail && isWorkingBrowserDetailCurrent && !viewerIdentityError">
        <ControlledFileBrowseRecords v-show="controlledDetailTab === 'overview'" ref="controlledBrowseRecordsRef"
          :key="String(fileDetail.id)" :file="fileDetail" :read-authority="readDetailAuthority"
          :category-name="categoryNameMap.get(fileDetail.categoryId) || '未记录'"
          :directory-name="directoryNameMap.get(fileDetail.directoryId) || fileDetail.directoryPath || '未记录'"
          :user-names="userNameMap" :department-names="deptNameMap" @refresh="reloadAll" @open-project="openDccProjectCode" />
        <ControlledDetailVersionPanel v-if="controlledDetailTab === 'version'" :file="fileDetail" :user-names="userNameMap"
          :can-view-artifacts="detailActionState.canPreview" :can-partial-revision="canStartControlledRevision" :can-replacement-revision="canStartControlledRevision"
          @revision="openControlledRevision" @view-artifacts="openPreview" @open-version="openHistoryDetail" />
        <ControlledDetailApprovalPanel v-if="controlledDetailTab === 'approval'" :file="fileDetail"
          :bpm-round="detailReadSelectionState.selection?.bpmRound" :application-type="detailReadSelectionState.selection?.applicationType"
          :body-read-context="detailReadSelectionState.selection?.bodyReadContext" :read-authority="readDetailAuthority"
          :context-key="route.fullPath" :context-error="detailReadSelectionState.error" :user-names="approvalUserNameMap" />
        <ControlledDetailDistributionPanel v-if="controlledDetailTab === 'distribution'" :file="fileDetail" :user-names="userNameMap"
          :department-names="deptNameMap" :read-authority="readDetailAuthority" @locate-training-attachment="locateControlledTrainingAttachment" />
      </template>
    </section>
    <el-dialog v-if="useControlledDetailLayout" v-model="controlledRevisionVisible" :title="controlledRevisionIntent === 'PARTIAL' ? '局部变更申请' : '换版变更申请'" width="min(1100px, calc(100vw - 24px))" destroy-on-close>
      <DetailApplicationPanel v-if="fileDetail && controlledRevisionVisible && canStartControlledRevision" :key="`${fileDetail.id}-${controlledRevisionIntent}`"
        :file="fileDetail" initial-open :initial-intent="controlledRevisionIntent"
        @submitted="controlledRevisionVisible = false; handleApplicationSubmitted($event)" @prepare-body="prepareApplicationBody" />
    </el-dialog>
    <DetailApplicationPanel v-if="isRejectedUploadApplicationPage && fileDetail" :key="`restart-upload-${fileDetail.id}`"
      :file="fileDetail" initial-open restart-upload @submitted="handleApplicationSubmitted">
      <template #restart-scope="{ attributes }">
        <dl class="restart-upload-fields">
          <div><dt>目标范围</dt><dd>{{ attributes.libraryScope === 'QMS' ? 'QMS 文件' : attributes.libraryScope === 'GENERAL' ? '通用文件' : '项目' }}</dd></div>
          <div><dt>DCC 项目</dt><dd>{{ currentDccProjectCodeText }}</dd></div>
          <div><dt>项目文件夹</dt><dd>{{ fileDetail.projectFolderName || '未记录' }}</dd></div>
        </dl>
      </template>
      <template #restart-information="{ busy }">
        <dl class="restart-upload-fields">
          <div><dt>文件名称</dt><dd>{{ fileDetail.fileName || fileDetail.title }}</dd></div>
          <div><dt>文件类型</dt><dd>{{ [fileDetail.fileTypeLevel1, fileDetail.fileTypeLevel2, fileDetail.fileTypeLevel3, fileDetail.fileTypeLevel4, fileDetail.fileTypeLevel5].filter(Boolean).join(' / ') || '未记录' }}</dd></div>
          <div><dt>文件类别</dt><dd>{{ categoryNameMap.get(fileDetail.categoryId) || '未记录' }}</dd></div>
          <div><dt>文件编号</dt><dd>{{ fileDetail.fileNumber || '未记录' }}</dd></div>
          <div><dt>初始版本号</dt><dd>{{ getDccVersionDisplayText(fileDetail.versionNo) }}</dd></div>
          <div><dt>产品编号</dt><dd><ProductCodeLink :code="fileDetail.productCode" empty-text="未记录" /> {{ fileDetail.productName }}</dd></div>
          <div><dt>登记说明</dt><dd class="whitespace-pre-wrap">{{ fileDetail.remark || '无' }}</dd></div>
        </dl>
        <el-button v-if="canEditMetadata" link type="primary" :disabled="busy" @click="openMetadataDialog">修改基础信息</el-button>
      </template>
      <template #restart-preview>
        <el-alert v-if="detailBodyPreviewState.error" :title="detailBodyPreviewState.error" type="error" :closable="false" />
        <ReviewDocumentPreview :controlled-file-id="controlledFileId" :source="detailBodyPreviewState.source"
          :file="fileDetail" :context="detailBodyPreviewState.context" :context-error="detailBodyPreviewState.error" />
      </template>
      <template #restart-history="{ source }">
        <DetailApplicationHistory v-if="source" :key="String(source.id)" :file-id="source.id"
          :expected-version-no="source.versionNo" :primary-application-type="'UPLOAD'" :primary-bpm-round="source.processInstanceId"
          :read-authority="readDetailAuthority" :context-key="`restart-source-${fileDetail.id}-${source.id}`" lock-primary-round show-node-records />
      </template>
      <template #restart-relations>
        <DetailRelationsPanel v-if="fileDetail.masterId && fileDetail.dccProjectCodeId" :key="String(fileDetail.id)"
          :file="fileDetail" :read-authority="readDetailAuthority" :body-read-context="detailBodyPreviewState.context" :allow-edit="false" />
      </template>
    </DetailApplicationPanel>
    <ContentWrap v-if="restartUploadEntryRequested && !isRejectedUploadApplicationPage" class="dcc-detail-surface">
      <h1 class="text-24px font-700">受控文件提交</h1>
      <el-alert :title="restartUploadEntryBlocker" type="warning" :closable="false" show-icon />
      <p>原申请及驳回记录保留。请从原申请进入重新发起，系统会核对并打开本次申请工作稿。</p>
      <el-button v-if="canOpenRejectedUploadRestart" type="primary" :loading="applicationRestartLoading"
        @click="restartCurrentApplication()">打开本次重新申请</el-button>
      <el-button @click="router.back()">返回</el-button>
    </ContentWrap>
    <template v-if="!isRejectedUploadApplicationPage && !restartUploadEntryRequested">
    <ContentWrap v-if="fileDetail?.canEditFile === true && !fileChangesLocked && showDetailManagementActions && isCurrentFileRequester && (rejectedUploadRestartOnly || ['REJECTED', 'WITHDRAWN'].includes(fileDetail.status)) && checkPermi(['dcc:controlled-file:submit', 'dcc:controlled-file:edit']) && (rejectedUploadRestartOnly || ['dcc-controlled-file-upload', 'dcc-controlled-file-revision'].includes(fileDetail.processDefinitionKey || ''))">
      <p>原申请及签名保留。重新发起将带出上次填写的信息、正文和附件，可直接核对后提交。</p>
      <template v-if="fileDetail.changeType === 'REVISION'">
        <el-button type="primary" :loading="applicationRestartLoading" @click="restartCurrentApplication('PARTIAL')">发起局部变更</el-button>
        <el-button type="primary" :loading="applicationRestartLoading" @click="restartCurrentApplication('REPLACEMENT')">发起换版变更</el-button>
        <el-button v-if="fileDetail.revisionSourceControlledFileId" @click="openRestartObsolete">发起作废</el-button>
      </template>
      <el-button v-else type="primary" :loading="applicationRestartLoading" @click="restartCurrentApplication()">重新发起本次申请</el-button>
    </ContentWrap>
    <DetailApplicationPanel
      v-if="(!useControlledDetailLayout || fileDetail?.status === 'WORKING') && fileDetail && !pendingRevisions.length && showDetailManagementActions && !isExternalReviewProcess && checkPermi(['dcc:controlled-file:submit', 'dcc:controlled-file:edit']) && canPrepareFileApplication"
      :key="String(fileDetail.id)" :file="fileDetail"
      :initial-open="route.query.restartApplication === '1'"
      :initial-intent="route.query.revisionIntent === 'PARTIAL' || route.query.revisionIntent === 'REPLACEMENT' ? route.query.revisionIntent : undefined"
      :initial-iteration-id="typeof route.query.revisionIterationId === 'string' ? route.query.revisionIterationId : undefined"
      @submitted="handleApplicationSubmitted" @prepare-body="prepareApplicationBody"
    />
    </template>
    <div v-if="!isRejectedUploadApplicationPage && !restartUploadEntryRequested" class="dcc-detail-layout" :class="{ 'dcc-review-layout': isApprovalUploadHandlingPage }">
    <template v-if="!useControlledDetailLayout">

    <ContentWrap class="dcc-detail-surface">
      <div class="detail-header-shell">
        <div>
          <div class="detail-identity-row flex items-center gap-10px">
            <div class="detail-file-name">{{ fileDetail?.fileName || fileDetail?.title || '受控文件详情' }}</div>
            <el-tag :type="getDetailStatusTagType(fileDetail?.status)">
              {{ getDetailStatusLabel(fileDetail?.status) }}
            </el-tag>
            <el-tag v-if="fileDetail?.modifying" type="warning">修改中</el-tag>
            <el-tag v-if="fileDetail?.status === 'SUPERSEDED'" type="info">历史版</el-tag>
            <el-tag v-if="isCurrentActiveVersion" type="success" effect="dark">
              当前受控版本 / ACTIVE / {{ getDccVersionDisplayText(fileDetail?.versionNo) }}
            </el-tag>
          </div>
          <div class="mt-8px flex flex-wrap items-center gap-10px text-13px text-[var(--el-text-color-secondary)]">
            <span>文件编号：{{ fileDetail?.fileNumber || '-' }}</span>
            <span>版本：{{ getDccVersionDisplayText(fileDetail?.versionNo) }}</span>
            <span v-if="!isApprovalUploadHandlingPage">生效日期：{{ formatControlledFileDate(fileDetail?.effectiveDate) }}</span>
          </div>
        </div>
        <div class="detail-action-bar">
          <el-button @click="router.back()"><Icon icon="ep:back" class="mr-5px" />返回</el-button>
          <el-button v-if="canWithdraw" data-testid="dcc-withdraw-application" type="danger" plain
            :loading="withdrawLoading" @click="handleWithdraw">撤回申请</el-button>
          <el-button v-if="canUploadApplicantTrainingRecord" data-testid="dcc-detail-upload-training-record"
            type="primary" :loading="applicantTrainingRecordDialog.submitting"
            @click="openApplicantTrainingRecordDialog">
            <Icon icon="ep:upload" class="mr-5px" />上传培训记录
          </el-button>
          <el-dropdown v-if="fileDetail && showDetailManagementActions" trigger="click">
            <el-button plain :loading="detailMoreActionLoading || detailDangerActionLoading">更多<Icon icon="ep:arrow-down" class="ml-4px" /></el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item v-if="detailActionState.canAcknowledgeTraining" @click="handleAcknowledgeTraining">确认培训</el-dropdown-item>
                <el-dropdown-item v-if="canReadDistributionReceipts" @click="openDistributionReceipts">发送与签收</el-dropdown-item>
                <el-dropdown-item v-if="canSubmitPublishAction" @click="openPublishDialog">生效申请</el-dropdown-item>
                <el-dropdown-item v-if="detailActionState.canPreview" @click="openPreview">预览受控文件</el-dropdown-item>
                <el-dropdown-item v-if="checkoutDownloadAllowed || controlledDownloadAllowed" :disabled="controlledDownloadLoading" @click="handleDetailMoreCommand('download-body')">下载正文</el-dropdown-item>
                <el-dropdown-item v-if="controlledPrintAllowed" v-hasPermi="['dcc:controlled-file:print', 'dcc:controlled-file:edit']" @click="openControlledPrintDialog">受控打印</el-dropdown-item>
                <el-dropdown-item v-if="canOpenBpmDetail" @click="handleDetailMoreCommand('bpm-detail')">BPM 详情</el-dropdown-item>
                <el-dropdown-item v-if="canEditMetadata" @click="handleDetailMoreCommand('edit-metadata')">修改基础信息</el-dropdown-item>
                <el-dropdown-item v-if="canInspectLifecycleProjection" @click="handleDetailMoreCommand('inspect-lifecycle-projection')">校验生命周期投影</el-dropdown-item>
                <el-dropdown-item v-if="approvalHistoryPrintAllowed" @click="handleDetailMoreCommand('print-process')">流程打印</el-dropdown-item>
                <el-dropdown-item v-if="approvalHistoryExportAllowed" @click="handleDetailMoreCommand('export-process-word')">流程导出 Word</el-dropdown-item>
                <el-dropdown-item v-if="detailActionState.canRetryFinalization && canRetryStampPermission" divided @click="handleDetailDangerCommand('retry-stamp')">重试生效</el-dropdown-item>
                <el-dropdown-item v-if="canDeleteWithdrawnFlow" @click="handleDetailDangerCommand('delete-withdrawn-flow')">删除流程</el-dropdown-item>
                <el-dropdown-item v-if="canResubmitWithdrawnFlow" @click="handleDetailDangerCommand('resubmit-withdrawn-flow')">重新提交</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
          <el-button v-if="showDetailManagementActions && !isApprovalUploadHandlingPage && fileDetail"
            data-testid="dcc-detail-working-browser" :disabled="!isWorkingBrowserDetailCurrent" plain
            @click="openWorkingFileInBrowser">更多操作</el-button>
        </div>
      </div>
      <el-alert
        v-if="fileDetail && !fileDetail.canPreview && fileDetail.previewUnavailableReason"
        data-testid="dcc-detail-preview-unavailable"
        class="mt-16px"
        type="error"
        :closable="false"
        show-icon
        :title="fileDetail.previewUnavailableReason"
      />
      <div
        v-if="fileDetail && showDetailManagementActions"
        class="detail-handling-summary"
        data-testid="dcc-detail-handling-summary"
      >
        <div class="detail-handling-summary__item">
          <div class="detail-handling-summary__label">页面模式</div>
          <div class="detail-handling-summary__value">
            {{ approvalTodoTask ? '待我审批/签名处理态' : '详情查看态' }}
          </div>
        </div>
        <div class="detail-handling-summary__item">
          <div class="detail-handling-summary__label">下一步</div>
          <div class="detail-handling-summary__value">
            {{ detailHandlingSummary.nextStep }}
          </div>
        </div>
        <div class="detail-handling-summary__item">
          <div class="detail-handling-summary__label">责任面</div>
          <div class="detail-handling-summary__value">
            {{ detailHandlingSummary.responsibilityHint }}
          </div>
        </div>
        <div class="detail-handling-summary__item">
          <div class="detail-handling-summary__label">当前阶段</div>
          <div class="detail-handling-summary__value">
            {{ currentStageLabel }}
          </div>
        </div>
        <div class="detail-handling-summary__item">
          <div class="detail-handling-summary__label">阻塞原因</div>
          <div class="detail-handling-summary__value detail-handling-summary__value--blocker">
            {{ detailBlockingReason }}
          </div>
        </div>
      </div>
      <el-alert
        v-if="showDetailManagementActions && detailActionProjectionMessages.length"
        class="mt-12px"
        type="warning"
        :closable="false"
        show-icon
        :title="detailActionProjectionMessages.join('；')"
      />
      <el-alert
        v-if="showDetailManagementActions && obsoleteActionLocked"
        class="mt-12px"
        data-testid="dcc-obsolete-action-lock"
        :closable="false"
        show-icon
        type="warning"
        :title="obsoleteActionLockTitle"
        :description="obsoleteActionLockDescription"
      >
        <template v-if="activeObsoleteAction?.bpmProcessInstanceId" #default>
          <el-button link type="primary" @click="openBpmDetail(activeObsoleteAction.bpmProcessInstanceId)">查看 BPM 详情</el-button>
          <el-button
            link
            type="warning"
            :loading="obsoleteCancelLoading"
            @click="cancelActiveObsoleteAction"
          >
            撤回作废申请
          </el-button>
        </template>
      </el-alert>
      <el-alert
        v-if="showDetailManagementActions && activeObsoleteActionError"
        class="mt-12px"
        data-testid="dcc-obsolete-action-lock-error"
        :closable="false"
        show-icon
        type="error"
        title="作废动作状态加载失败"
        :description="activeObsoleteActionError"
      />
      <el-alert
        v-if="showDetailManagementActions && publishActionLocked"
        class="mt-12px"
        data-testid="dcc-publish-action-lock"
        :closable="false"
        show-icon
        type="warning"
        :title="publishActionLockTitle"
        :description="publishActionLockDescription"
      >
        <template v-if="activePublishAction?.bpmProcessInstanceId" #default>
          <el-button link type="primary" @click="openBpmDetail(activePublishAction.bpmProcessInstanceId)">查看 BPM 详情</el-button>
          <el-button
            link
            type="warning"
            :loading="publishCancelLoading"
            @click="cancelActivePublishAction"
          >
            撤回生效申请
          </el-button>
        </template>
      </el-alert>
      <el-alert
        v-if="showDetailManagementActions && activePublishActionError"
        class="mt-12px"
        data-testid="dcc-publish-action-lock-error"
        :closable="false"
        show-icon
        type="error"
        title="生效动作状态加载失败"
        :description="activePublishActionError"
      />
      <el-alert
        v-if="showDetailManagementActions && manualReleasePermissionGapVisible"
        class="mt-12px"
        data-testid="dcc-manual-release-permission-gap"
        :closable="false"
        show-icon
        type="warning"
        title="待下发：当前账号缺少下发权限"
        description="当前版本已进入待下发，但页面没有可用的下发动作。请为当前文控角色配置该文件类别的 DISTRIBUTE 分发规则和下发权限后再操作。"
      />
      <el-alert
        v-if="showDetailManagementActions && controlledPrintPermissionHintVisible"
        class="mt-12px"
        data-testid="dcc-controlled-print-permission-hint"
        :closable="false"
        show-icon
        type="info"
        :title="controlledPrintPermissionHintTitle"
        :description="controlledPrintPermissionHintDescription"
      />
      <div
        v-if="showLifecycleTraceSections && fileAccessExplanation"
        class="detail-access-explanation"
        data-testid="dcc-detail-access-explanation"
      >
        <div class="detail-access-explanation__title">查阅权限说明</div>
        <div class="detail-access-explanation__grid">
          <div class="detail-access-explanation__item">
            <span class="detail-access-explanation__label">详情</span>
            <span class="detail-access-explanation__value">
              {{
                formatAccessExplanation(
                  fileAccessExplanation.detailSource,
                  fileAccessExplanation.detailReason || fileAccessExplanation.detailDeniedReason
                )
              }}
            </span>
          </div>
          <div class="detail-access-explanation__item">
            <span class="detail-access-explanation__label">已发布查看</span>
            <span class="detail-access-explanation__value">
              {{
                formatAccessExplanation(
                  fileAccessExplanation.publishedPreviewSource,
                  fileAccessExplanation.publishedPreviewReason
                )
              }}
            </span>
          </div>
          <div class="detail-access-explanation__item">
            <span class="detail-access-explanation__label">待审原件</span>
            <span class="detail-access-explanation__value">
              {{
                formatAccessExplanation(
                  fileAccessExplanation.pendingPreviewSource,
                  fileAccessExplanation.pendingPreviewReason
                )
              }}
            </span>
          </div>
          <div class="detail-access-explanation__item">
            <span class="detail-access-explanation__label">下载</span>
            <span class="detail-access-explanation__value">
              {{
                formatAccessExplanation(
                  fileAccessExplanation.downloadSource,
                  fileAccessExplanation.downloadReason || fileAccessExplanation.downloadDeniedReason
                )
              }}
            </span>
          </div>
        </div>
      </div>
      <el-alert
        v-if="showLifecycleTraceSections && accessExplanationError"
        class="mt-12px"
        :title="accessExplanationError"
        type="warning"
        :closable="false"
      />
    </ContentWrap>

    <ReviewSectionNavigation v-if="isApprovalUploadHandlingPage" :sections="reviewSections" />
    <template v-if="isApprovalUploadHandlingPage">
      <section ref="reviewOverviewRef" class="review-section">
      <ContentWrap class="dcc-detail-surface mt-16px" data-testid="dcc-approval-upload-view">
        <div class="approval-file-overview-scroll">
        <el-descriptions class="approval-file-overview" title="文件概览" :column="3" label-width="112px" border data-testid="dcc-approval-file-overview">
          <el-descriptions-item label="项目">{{ currentDccProjectCodeText }}</el-descriptions-item>
          <el-descriptions-item v-if="isExternalReviewProcess" label="提交目录">{{ fileDetail?.directoryPath || '未记录' }}</el-descriptions-item>
          <el-descriptions-item v-else label="存储文件夹">{{ fileDetail?.projectFolderName || '未记录' }}</el-descriptions-item>
          <el-descriptions-item label="文件分类">{{ categoryNameMap.get(fileDetail?.categoryId || 0) || '未记录' }}</el-descriptions-item>
          <el-descriptions-item label="产品编号"><ProductCodeLink :code="fileDetail?.productCode" empty-text="未记录" /></el-descriptions-item>
          <el-descriptions-item label="产品名称">{{ fileDetail?.productName || '未记录' }}</el-descriptions-item>
          <el-descriptions-item label="编制人">{{ fileDetail?.fileOwnerNicknameSnapshot || fileDetail?.fileOwnerUsernameSnapshot || '未记录' }}</el-descriptions-item>
          <el-descriptions-item label="提交备注"><span class="whitespace-pre-wrap">{{ fileDetail?.remark || '无' }}</span></el-descriptions-item>
          <el-descriptions-item label="申请生效方式">
            {{ fileDetail?.effectiveMode ? effectiveFacts(fileDetail).modeText : '未记录' }}
            <span v-if="fileDetail?.effectiveDate">（预设生效日期：{{ fileDetail.effectiveDate }}）</span>
          </el-descriptions-item>
          <el-descriptions-item label="培训要求">{{ approvalHandlingTrainingText }}</el-descriptions-item>
        </el-descriptions>
        </div>
      </ContentWrap>
      </section>
      <section ref="reviewBodyRef" class="review-section">
      <ContentWrap class="dcc-detail-surface">
        <section class="dcc-approval-upload-preview min-w-0 w-full" data-testid="dcc-approval-upload-file-preview">
          <div class="mb-10px text-15px font-600">正文与附件</div>
          <el-alert v-if="detailBodyPreviewState.error" :title="detailBodyPreviewState.error" type="error" :closable="false" show-icon />
          <div ref="reviewBodyContentRef"></div>
          <ReviewDocumentPreview
            ref="approvalBodyViewerRef" :controlled-file-id="controlledFileId"
            :source="detailBodyPreviewState.source" :file="fileDetail"
            :context="detailBodyPreviewState.context" :context-error="detailBodyPreviewState.error"
          />
        </section>
      </ContentWrap>
      </section>

      <section ref="reviewTaskRef" class="review-section">
      <ContentWrap
        v-loading="approvalLoading"
        class="dcc-detail-surface mt-16px"
        :class="{ 'signoff-current-task-panel': isActualSignoffReviewPage || isMatrixApprovalPage }"
        data-testid="dcc-approval-upload-action-panel"
      >
        <div class="text-15px font-600" :class="isActualSignoffReviewPage || isMatrixApprovalPage ? 'mb-6px' : 'mb-10px'">当前任务</div>
        <div v-if="approvalTodoTask">
          <div v-if="isActualSignoffReviewPage" data-testid="dcc-signoff-current-task">
            <div class="text-15px font-600">{{ currentApprovalTaskName }}</div>
            <div class="mt-4px text-13px text-[var(--el-text-color-secondary)]">已完成 {{ actualSignoffStage?.completionText || '尚未读取' }} · {{ actualSignoffStage ? (actualSignoffStage.isCompleted ? '已完成' : actualSignoffStage.isCurrent ? '待处理' : '待进入') : '尚未读取' }}</div>
          </div>
          <div v-else-if="isMatrixApprovalPage" data-testid="dcc-matrix-approval-current-task">
            <div class="text-15px font-600">{{ currentApprovalTaskName }}</div>
            <div class="mt-4px text-13px text-[var(--el-text-color-secondary)]">已完成 {{ matrixApprovalStage?.completionText ?? '尚未读取' }} · {{ matrixApprovalStage ? (matrixApprovalStage.isCompleted ? '已完成' : matrixApprovalStage.isCurrent ? '待处理' : '待进入') : '尚未读取' }}</div>
          </div>
          <template v-else>
          <div v-if="!canShowSignoffAssignment" class="text-14px font-600">{{ currentApprovalTaskName }}</div>
          <div v-if="!canShowSignoffAssignment" class="mt-6px text-13px text-[var(--el-text-color-secondary)]">
            {{ currentStageSameLayerHint }}
          </div>
          </template>
          <div
            v-if="isReturnedApplicantTask"
            class="mt-6px text-13px text-[var(--el-color-warning)]"
            data-testid="dcc-returned-applicant-rework-guide"
          >
            有流程回退，需先到受控浏览检出并检入修正文档，生成新的待提交受控文件版本后再提交审批。
          </div>
          <DetailSignoffAssignment
            ref="signoffAssignmentRef"
            v-if="fileDetail && approvalTodoTask && canShowSignoffAssignment"
            :blocked="actionDialog?.visible"
            :department-names="deptNameMap" :user-names="approvalUserNameMap"
            :file-id="fileDetail.id" :process-instance-id="approvalProcessInstanceId" :task-id="String(approvalTodoTask.id)"
            @state="handleSignoffAssignmentState" @saved="handleSignoffAssignmentSaved"
          >
            <template #actions="{ disabled }">
              <el-button type="danger" plain :disabled="disabled" @click="openActionDialog('reject')">
                {{ approvalActionLabels.rejectText }}
              </el-button>
            </template>
          </DetailSignoffAssignment>
          <div v-if="!canShowSignoffAssignment && !isSupervisorReviewPage && !isActualSignoffReviewPage && !isMatrixApprovalPage && !isDocControlReviewPage" class="mt-14px flex flex-wrap gap-8px">
            <el-button v-if="isReturnedApplicantTask" type="primary" @click="openReturnedApplicantReworkInBrowser">
              去修改正文
            </el-button>
            <el-button v-else-if="!isDelayedEffectiveTask && (!isSignoffTask || signoffReadyForReview)" type="primary" @click="openActionDialog('approve')">
              {{ approvalActionLabels.approveText }}
            </el-button>
            <el-button v-if="!canShowSignoffAssignment && !isReturnedApplicantTask && !isDelayedEffectiveTask" type="danger" plain @click="openActionDialog('reject')">
              {{ approvalActionLabels.rejectText }}
            </el-button>
            <el-button v-if="isExternalReviewProcess && returnTargetOptions.length > 0" plain @click="openTaskActionDialog('return')">
              <Icon icon="ep:back" class="mr-5px" />
              回退
            </el-button>
            <el-button v-if="isExternalReviewProcess && !isReturnedApplicantTask" plain @click="openTaskActionDialog('transfer')">
              <Icon icon="fa:share-square-o" class="mr-5px" />
              转办
            </el-button>
            <el-button v-if="isExternalReviewProcess && !isReturnedApplicantTask" plain @click="openTaskActionDialog('sign')">
              <Icon icon="ep:plus" class="mr-5px" />
              加签
            </el-button>
          </div>
        </div>
        <p v-else-if="isSupervisorReviewPage" class="text-13px text-[var(--el-text-color-secondary)]">{{ supervisorReviewBlockedReason }}</p>
        <p v-else class="text-13px text-[var(--el-text-color-secondary)]">当前没有待处理审批任务</p>
      </ContentWrap>
      </section>
    </template>

    <ContentWrap class="dcc-detail-surface" v-if="!showLifecycleTraceSections && !isApprovalUploadHandlingPage">
      <ControlledFileAttachments :checkout-download-allowed="checkoutDownloadAllowed" :file="fileDetail" :body-read-context="detailBodyPreviewState.context" :context-error="detailBodyPreviewState.error" />
    </ContentWrap>

    <ContentWrap class="dcc-detail-surface" v-if="fileDetail && !isApprovalUploadHandlingPage" data-testid="dcc-detail-formal-version-facts">
      <el-descriptions :column="2" border>
        <el-descriptions-item label="实际变更类型">{{ revisionChangeLabel(fileDetail.revisionChangeType) }}</el-descriptions-item>
        <el-descriptions-item label="升版申请尝试">{{ fileDetail.revisionAttemptNo ?? '未记录' }}</el-descriptions-item>
        <el-descriptions-item label="文件编制人">{{ fileDetail.fileOwnerNicknameSnapshot ? `${fileDetail.fileOwnerNicknameSnapshot}（${fileDetail.fileOwnerUsernameSnapshot}）` : '未记录' }}</el-descriptions-item>
        <el-descriptions-item label="来源受控版本">{{ getDccVersionDisplayText(fileDetail.revisionSourceVersionNo) }}</el-descriptions-item>
        <el-descriptions-item label="选用正文小版本">{{ getDccVersionDisplayText(fileDetail.selectedIterationVersionNo) }}</el-descriptions-item>
        <el-descriptions-item label="变更说明">{{ fileDetail.changeDescription || '未记录' }}</el-descriptions-item>
        <el-descriptions-item label="受控日期">{{ fileDetail.controlledTime || '尚未受控' }}</el-descriptions-item>
        <el-descriptions-item v-if="fileDetail.effectiveMode === 'DELAYED'" label="延迟生效时间">{{ formatDelayedEffectiveFact(fileDetail.delayedEffectiveTime) || '尚未确认' }}</el-descriptions-item>
        <el-descriptions-item v-if="fileDetail.effectiveMode === 'DELAYED'" label="延迟确认实际完成时间">
        <ControlledFileSignatureTime :file="fileDetail" :signature-id="fileDetail.delayedEffectiveSignatureId" />
      </el-descriptions-item>
        <el-descriptions-item v-if="fileDetail.effectiveMode !== 'DELAYED'" label="预设生效日期">{{ fileDetail.effectiveDate || '未记录' }}</el-descriptions-item>
        <el-descriptions-item :label="effectiveFacts(fileDetail).effectiveLabel">{{ effectiveFacts(fileDetail).effectiveText }}</el-descriptions-item>
        <el-descriptions-item label="日常启用时间">{{ fileDetail.activatedTime || '尚未启用' }}</el-descriptions-item>
        <el-descriptions-item label="下发时间">{{ fileDetail.distributedTime || '尚未下发' }}</el-descriptions-item>
      </el-descriptions>
      <details class="mt-12px">
        <summary>技术追溯信息</summary>
        <el-descriptions :column="2" border>
          <el-descriptions-item label="文件记录身份">#{{ fileDetail.id }}</el-descriptions-item>
          <el-descriptions-item label="返工前驱文件">{{ fileDetail.reworkPredecessorControlledFileId ? `#${fileDetail.reworkPredecessorControlledFileId}` : '未记录' }}</el-descriptions-item>
          <el-descriptions-item label="本版本 BPM">{{ fileDetail.processInstanceId || '未绑定' }}</el-descriptions-item>
          <el-descriptions-item label="编制人批准签名">{{ fileDetail.fileOwnerSignatureId ? `#${fileDetail.fileOwnerSignatureId} · BPM ${fileDetail.fileOwnerProcessInstanceId}` : '未记录' }}</el-descriptions-item>
          <el-descriptions-item v-if="fileDetail.effectiveMode === 'DELAYED'" label="延迟确认签名">{{ fileDetail.delayedEffectiveSignatureId ? `#${fileDetail.delayedEffectiveSignatureId}` : '未记录' }}</el-descriptions-item>
          <el-descriptions-item v-if="fileDetail.effectiveMode === 'DELAYED'" label="延迟确认轮次">{{ fileDetail.delayedEffectiveProcessInstanceId || '未记录' }}</el-descriptions-item>
        </el-descriptions>
      </details>
      <el-alert
        v-if="fileDetail.status === 'CONTROLLED_PENDING_EFFECTIVE'" class="mt-12px" type="warning" :closable="false"
        :title="`${fileDetail.effectiveDate || '生效日期未记录'} 生效，生效前不得执行；旧版保持当前执行版。`" />
    </ContentWrap>
    <ContentWrap v-if="showDetailManagementActions && pendingRevisions.length" aria-label="正在办理的正式变更">
      <el-descriptions v-for="application in pendingRevisions" :key="String(application.id)" title="本次变更申请" :column="2" border class="mt-12px">
        <el-descriptions-item label="实际变更类型">{{ revisionChangeLabel(application.revisionChangeType) }}</el-descriptions-item>
        <el-descriptions-item label="当前阶段">{{ getDetailStatusLabel(application.status) }}</el-descriptions-item>
        <el-descriptions-item label="来源受控版本">{{ getDccVersionDisplayText(application.revisionSourceVersionNo) }}</el-descriptions-item>
        <el-descriptions-item label="选中小版本">{{ getDccVersionDisplayText(application.selectedIterationVersionNo) }}</el-descriptions-item>
        <el-descriptions-item label="目标受控版本">{{ getDccVersionDisplayText(application.versionNo) }}</el-descriptions-item>
        <el-descriptions-item label="变更说明">{{ application.changeDescription || '未记录' }}</el-descriptions-item>
        <el-descriptions-item label="申请详情"><el-button link type="primary" @click="openHistoryDetail(application.id)">查看本次变更及审批进度</el-button></el-descriptions-item>
      </el-descriptions>
    </ContentWrap>
    <DetailSignoffAssignment
      ref="signoffAssignmentRef"
      v-if="!isApprovalUploadHandlingPage && fileDetail && approvalTodoTask && canShowSignoffAssignment"
      :blocked="actionDialog?.visible"
      :department-names="deptNameMap" :user-names="approvalUserNameMap"
      :file-id="fileDetail.id" :process-instance-id="approvalProcessInstanceId" :task-id="String(approvalTodoTask.id)"
      @state="handleSignoffAssignmentState" @saved="handleSignoffAssignmentSaved"
    >
      <template #actions="{ disabled }">
        <el-button type="danger" plain :disabled="disabled" @click="openActionDialog('reject')">
          {{ approvalActionLabels.rejectText }}
        </el-button>
      </template>
    </DetailSignoffAssignment>
    <ContentWrap class="dcc-detail-surface" v-if="isDelayedEffectiveTask" aria-label="延迟生效确认办理">
      <el-alert v-if="delayedConfirmationError" :title="delayedConfirmationError" type="error" :closable="false" />
      <el-button v-if="delayedConfirmationError" @click="loadDelayedConfirmation">重新读取本轮确认任务</el-button>
      <DelayedEffectiveConfirmationPanel v-if="delayedConfirmationContext" :context="delayedConfirmationContext"
        :save="saveDelayedConfirmation" @saved="reloadAll" />
    </ContentWrap>

    <section ref="reviewApplicationRef" :class="{ 'review-section': isApprovalUploadHandlingPage }">
    <div v-if="isApprovalUploadHandlingPage && !isSupervisorReviewPage" class="mb-12px text-15px font-600" data-testid="dcc-approval-application-heading">申请与审批</div>
    <DetailApplicationHistory
      v-if="fileDetail?.id && hasRelationApplicationContext && !isExternalReviewProcess" :key="relationApplicationContextKey" :file-id="fileDetail.id"
      :expected-version-no="fileDetail.versionNo"
      :read-authority="readDetailAuthority"
      :body-read-context="detailReadSelectionState.selection?.bodyReadContext || (detailBodyPreviewState.context?.intent !== 'DAILY' ? detailBodyPreviewState.context : undefined)"
      :primary-application-type="detailReadSelectionState.selection?.applicationType"
      :primary-bpm-round="applicationRoundSelection.primaryBpmRound"
      :context-key="applicationRoundContextKey"
      :context-error="applicationRoundSelection.blockedReason"
      :lock-primary-round="applicationRoundSelection.lockPrimaryRound" show-node-records
      @selection-change="onApplicationSelectionChange" />
    <ContentWrap v-if="isExternalReviewProcess" class="dcc-detail-surface" data-testid="dcc-external-approval-progress">
      <el-alert v-if="approvalProgressError" :title="approvalProgressError" type="error" :closable="false" />
      <el-table v-else :data="displayStageProgressList" border>
        <el-table-column prop="stageName" label="审批环节" min-width="140" />
        <el-table-column label="办理人" min-width="140"><template #default="{ row }">{{ formatStageProgressActors(row) }}</template></el-table-column>
        <el-table-column prop="completionText" label="完成进度" min-width="100" />
        <el-table-column label="处理时间" min-width="175"><template #default="{ row }">{{ formatStageProgressTime(row) }}</template></el-table-column>
        <el-table-column label="电子签名" min-width="140"><template #default="{ row }">{{ formatStageSignatureStatus(row) }}</template></el-table-column>
      </el-table>
    </ContentWrap>
    </section>
    <el-alert
      v-if="relationApplicationSelectionError" :title="relationApplicationSelectionError"
      type="error" :closable="false" />
    <section v-if="!isExternalReviewProcess" ref="reviewRelationsRef" :class="{ 'review-section': isApprovalUploadHandlingPage }">
    <DetailRelationsPanel
      v-if="fileDetail?.id && fileDetail.masterId && fileDetail.dccProjectCodeId"
      :key="String(fileDetail.id)" :file="fileDetail"
      :read-authority="readDetailAuthority"
      :application-selection="relationApplicationSelection"
      :body-read-context="detailReadSelectionState.selection?.bodyReadContext || (detailBodyPreviewState.context?.intent !== 'DAILY' ? detailBodyPreviewState.context : undefined)"
      :allow-edit="showDetailManagementActions && !rejectedUploadRestartOnly && !fileChangesLocked && !isExternalReviewProcess" />
    <ContentWrap v-else-if="isApprovalUploadHandlingPage" class="dcc-detail-surface">
      <p class="font-600">关联文件</p>
      <p>暂无关联文件</p>
    </ContentWrap>

    </section>
    <PublicationFollowupPanel v-if="fileDetail && isWorkingBrowserDetailCurrent && !detailReadSelectionState.error"
      :controlled-file-id="controlledFileId" :read-selection="detailReadSelectionState.selection" />

    <template v-if="showLifecycleTraceSections">
    <ContentWrap data-testid="dcc-detail-project-code-linkage" class="dcc-detail-surface mt-16px">
      <div class="detail-table-header mb-12px">
        <div>
          <div class="text-15px font-600">DCC 项目代码联动</div>
        </div>
        <div class="detail-project-code-linkage-actions">
          <el-button
            type="primary"
            plain
            :disabled="!fileDetail?.dccProjectCodeId"
            @click="fileDetail?.dccProjectCodeId && openDccProjectCode(fileDetail.dccProjectCodeId)"
          >
            <Icon icon="ep:connection" class="mr-5px" />
            关联文档入口
          </el-button>

        </div>
      </div>
      <div class="detail-project-code-linkage-grid">
        <div class="detail-project-code-linkage-card">
          <div class="detail-project-code-linkage-card__label">当前 DCC 项目</div>
          <div class="detail-project-code-linkage-card__value">{{ currentDccProjectCodeText }}</div>
        </div>
        <div class="detail-project-code-linkage-card">
          <div class="detail-project-code-linkage-card__label">当前文件分类</div>
          <div class="detail-project-code-linkage-card__value">{{ currentFileTypeTaxonomyText }}</div>
        </div>
        <div class="detail-project-code-linkage-card">
          <div class="detail-project-code-linkage-card__label">关联文件 ID</div>
          <div class="detail-project-code-linkage-card__value">{{ fileDetail?.id || '-' }}</div>
        </div>
        <div class="detail-project-code-linkage-card">
          <div class="detail-project-code-linkage-card__label">关联文档定位</div>
          <div class="detail-project-code-linkage-card__value">
            {{ fileDetail?.dccProjectCodeId ? '可跳转并定位当前文件类型' : '未绑定 DCC 项目代码' }}
          </div>
        </div>
      </div>
    </ContentWrap>

    <ContentWrap data-testid="dcc-detail-controlled-browser-linkage" class="dcc-detail-surface mt-16px">
      <div class="detail-table-header mb-12px">
        <div>
          <div class="text-15px font-600">受控浏览入口</div>
        </div>
        <el-button type="primary" plain :disabled="!fileDetail" @click="openControlledBrowserLocation">
          <Icon icon="ep:position" class="mr-5px" />
          查看受控版本正文
        </el-button>
      </div>
      <div class="controlled-browser-linkage-grid">
        <div class="controlled-browser-linkage-card">
          <div class="controlled-browser-linkage-card__label">最终目录路径</div>
          <div class="controlled-browser-linkage-card__value">{{ controlledBrowserDirectoryPath }}</div>
        </div>
        <div class="controlled-browser-linkage-card">
          <div class="controlled-browser-linkage-card__label">发布文件</div>
          <div class="controlled-browser-linkage-card__value">{{ publishedFileBusinessText }}</div>
        </div>
        <div class="controlled-browser-linkage-card">
          <div class="controlled-browser-linkage-card__label">盖章文件</div>
          <div class="controlled-browser-linkage-card__value">{{ stampedFileBusinessText }}</div>
        </div>
        <div class="controlled-browser-linkage-card">
          <div class="controlled-browser-linkage-card__label">当前执行受控版本来源</div>
          <div class="controlled-browser-linkage-card__value">{{ currentActiveVersionSourceText }}</div>
                <div class="controlled-browser-linkage-card__meta">高级信息：currentActiveVersionNo {{ getDccVersionDisplayText(fileDetail?.currentActiveVersionNo) }}</div>
        </div>
      </div>
    </ContentWrap>

    <ContentWrap
      v-if="isPublishCompletionSummaryVisible"
      data-testid="dcc-detail-publish-completion-summary"
      class="dcc-detail-surface mt-16px"
    >
      <div class="detail-table-header mb-12px">
        <div>
          <div class="text-15px font-600">{{ publishCompletionSummaryTitle }}</div>
          <div class="mt-4px text-12px text-[var(--el-text-color-secondary)]">
            {{ publishCompletionSummaryDescription }}
          </div>
        </div>
        <el-button type="primary" plain :disabled="!fileDetail" @click="openControlledBrowserLocation">
          <Icon icon="ep:position" class="mr-5px" />
          查看受控版本正文
        </el-button>
      </div>
      <div class="publish-completion-summary-grid">
        <div
          v-for="item in publishCompletionSummaryItems"
          :key="item.key"
          class="publish-completion-summary-card"
          :class="{ 'is-ok': item.ok, 'is-warning': !item.ok }"
        >
          <div class="publish-completion-summary-card__header">
            <span>{{ item.label }}</span>
            <el-tag size="small" :type="item.ok ? 'success' : 'warning'">
              {{ item.ok ? '已确认' : '需核验' }}
            </el-tag>
          </div>
          <div class="publish-completion-summary-card__value">{{ item.value }}</div>
          <div class="publish-completion-summary-card__description">{{ item.description }}</div>
        </div>
      </div>
    </ContentWrap>

    <ContentWrap v-if="!isBrowserTraceabilityPage" v-loading="approvalLoading" class="dcc-detail-surface mt-16px">
      <el-alert v-if="approvalProgressError" :title="approvalProgressError" type="error" :closable="false" />
      <el-alert v-else-if="approvalProgressNotice" :title="approvalProgressNotice" type="info" :closable="false" />
      <el-alert v-else-if="approvalLoading && !approvalProgressScope" title="正在核验审批流程" type="info" :closable="false" />
      <div class="mb-12px flex items-center justify-between gap-12px">
        <div class="text-15px font-600">审批阶段进度</div>
        <div class="text-13px text-[var(--el-text-color-secondary)]">
          当前阶段：{{ currentStageLabel }}
        </div>
      </div>
      <div class="stage-grid">
        <div
          v-for="stage in displayStageProgressList"
          :key="stage.stageCode"
          class="stage-card"
          :class="{
            'is-current': stage.isCurrent,
            'is-completed': stage.isCompleted
          }"
        >
          <div class="flex items-center justify-between gap-8px">
            <div class="font-600">{{ stage.stageName }}</div>
            <el-tag :type="stage.isCompleted ? 'success' : stage.isCurrent ? 'primary' : 'info'" size="small">
              {{ stage.isCompleted ? '已完成' : stage.isCurrent ? '当前阶段' : '待处理' }}
            </el-tag>
          </div>
          <div class="mt-10px text-22px font-700">{{ stage.completionText }}</div>
          <div class="mt-4px text-13px text-[var(--el-text-color-secondary)]">
            {{ stage.sameLayerHint }}
          </div>
          <div class="stage-card__meta">
            <span>处理人：{{ formatStageProgressActors(stage) }}</span>
            <span>处理时间：{{ formatStageProgressTime(stage) }}</span>
            <span>阶段证据：{{ formatStageSignatureStatus(stage) }}</span>
          </div>
        </div>
      </div>

      <div
        v-if="approvalTodoTask"
        class="mt-16px rounded-8px border border-solid border-[var(--el-border-color)] p-16px"
      >
        <div class="text-15px font-600">待我审批/签名处理态：{{ approvalActionLabels.dialogTitle }}</div>
        <div class="mt-6px text-13px text-[var(--el-text-color-secondary)]">
          当前任务：{{ currentApprovalTaskName }}
        </div>
        <div class="mt-6px text-13px text-[var(--el-text-color-secondary)]">
          {{ currentStageSameLayerHint }}
        </div>
        <div
          v-if="isReturnedApplicantTask"
          class="mt-6px text-13px text-[var(--el-color-warning)]"
          data-testid="dcc-returned-applicant-rework-guide"
        >
          有流程回退，需先到受控浏览检出并检入修正文档，生成新的待提交受控文件版本后再提交审批。
        </div>
        <div class="mt-14px flex flex-wrap gap-8px">
          <el-button v-if="isReturnedApplicantTask" type="primary" @click="openReturnedApplicantReworkInBrowser">
            去修改正文
          </el-button>
          <el-button v-else-if="!isDelayedEffectiveTask && (!isSignoffTask || signoffReadyForReview)" type="primary" @click="openActionDialog('approve')">
            {{ approvalActionLabels.approveText }}
          </el-button>
          <el-button v-if="!canShowSignoffAssignment && !isReturnedApplicantTask && !isDelayedEffectiveTask" type="danger" plain @click="openActionDialog('reject')">
            {{ approvalActionLabels.rejectText }}
          </el-button>
          <el-button v-if="isExternalReviewProcess && returnTargetOptions.length > 0" plain @click="openTaskActionDialog('return')">
            <Icon icon="ep:back" class="mr-5px" />
            回退
          </el-button>
          <el-button v-if="isExternalReviewProcess && !isReturnedApplicantTask" plain @click="openTaskActionDialog('transfer')">
            <Icon icon="fa:share-square-o" class="mr-5px" />
            转办
          </el-button>
          <el-button v-if="isExternalReviewProcess && !isReturnedApplicantTask" plain @click="openTaskActionDialog('sign')">
            <Icon icon="ep:plus" class="mr-5px" />
            加签
          </el-button>
        </div>
      </div>
    </ContentWrap>

    <ContentWrap class="dcc-detail-surface">
      <ControlledFileBasicInfoPanel
        :file="fileDetail"
        :category-name="categoryNameMap.get(fileDetail?.categoryId || 0) || '-'"
        :directory-name="directoryNameMap.get(fileDetail?.directoryId || 0) || fileDetail?.directoryPath || '-'"
        :requester-name="userNameMap.get(fileDetail?.requesterId || 0) || ''"
        :column="2"
        :show-product-recognition="canEditMetadata && !!fileDetail"
        :project-code-recognition-loading="projectCodeRecognitionLoading"
        @recognize-project-code="handleRecognizeProjectCode"
        @open-dcc-project-code="openDccProjectCode"
      />
    </ContentWrap>

    <ContentWrap class="dcc-detail-surface">
      <ControlledFileAttachments :checkout-download-allowed="checkoutDownloadAllowed" :file="fileDetail" :body-read-context="detailBodyPreviewState.context" :context-error="detailBodyPreviewState.error" />
    </ContentWrap>

    <ContentWrap class="dcc-detail-surface">
      <div class="mb-12px flex items-center justify-between gap-12px">
        <div class="text-15px font-600">关键记录时间线</div>
        <el-tag size="small" type="info">汇总 {{ detailLifecycleTimelineItems.length }} 项</el-tag>
      </div>
      <div class="detail-lifecycle-timeline" data-testid="dcc-detail-lifecycle-timeline">
        <template v-if="detailLifecycleTimelineItems.length">
          <div
            v-for="item in detailLifecycleTimelineItems"
            :key="item.key"
            class="detail-lifecycle-timeline__item"
          >
            <div class="detail-lifecycle-timeline__marker"></div>
            <div class="detail-lifecycle-timeline__content">
              <div class="detail-lifecycle-timeline__heading">
                <div class="detail-lifecycle-timeline__title">
                  {{ item.title }}
                </div>
                <el-tag :type="item.tagType" size="small">{{ item.categoryLabel }}</el-tag>
              </div>
              <div class="detail-lifecycle-timeline__time">
                <template v-if="item.signature">
                  实际完成时间
                  <SignatureTimeLink :signature-id="item.signature.id" :signer="item.actorText"
                    :signed-at="item.signature.signedAt" :completed-at="item.signature.businessOccurredAt ?? item.signature.signedAt" />
                </template>
                <span v-else>{{ item.timeText }}</span>
              </div>
              <div class="detail-lifecycle-timeline__description">{{ item.description }}</div>
              <div v-if="item.actorText" class="detail-lifecycle-timeline__actor">
                责任人：{{ item.actorText }}
              </div>
            </div>
          </div>
        </template>
        <el-empty v-else :image-size="72" description="暂无可汇总的时间记录" />
      </div>
    </ContentWrap>

    <ContentWrap class="dcc-detail-surface" v-if="fileDetail?.externalReview">
      <div class="mb-12px text-15px font-600">外来文件评审信息</div>
      <el-descriptions :column="2" border>
        <el-descriptions-item label="外来来源">
          {{ fileDetail.externalReview.externalSource || '-' }}
        </el-descriptions-item>
        <el-descriptions-item label="外来归属">
          {{ fileDetail.externalReview.externalOwner || '-' }}
        </el-descriptions-item>
        <el-descriptions-item label="评审原因" :span="2">
          {{ fileDetail.externalReview.reviewReason || '-' }}
        </el-descriptions-item>
        <el-descriptions-item label="参与人" :span="2">
          {{ resolveUserNames(fileDetail.externalReview.participantUserIds || []) }}
        </el-descriptions-item>
        <el-descriptions-item label="评审结论">
          {{ fileDetail.externalReview.reviewConclusion || '-' }}
        </el-descriptions-item>
        <el-descriptions-item label="输出文件">
          {{ fileDetail.externalReview.outputFileName || '-' }}
        </el-descriptions-item>
        <el-descriptions-item label="结论说明" :span="2">
          {{ fileDetail.externalReview.conclusionComment || '-' }}
        </el-descriptions-item>
        <el-descriptions-item label="闭环时间">
          {{ formatControlledFileDateTime(fileDetail.externalReview.closedTime) }}
        </el-descriptions-item>
      </el-descriptions>
    </ContentWrap>

    <ContentWrap class="dcc-detail-surface" data-testid="dcc-detail-route-snapshot-section">
      <UnifiedListTemplate
        table-key="dcc.controlledFile.detail.routeSnapshot"
        data-list-viewport="embedded"
        :query-model="detailListQueryModel"
        :filter-definitions="detailListFilterDefinitions"
        :show-quick-filter="false"
        :quick-filter-state="detailListQuickFilterState"
        :operator-options="detailListOperatorOptions"
        :columns="routeSnapshotColumns"
        :column-saving="routeSnapshotColumnSaving"
        :total="routeSnapshotRows.length"
        v-model:page="routeSnapshotListState.pageNo"
        v-model:limit="routeSnapshotListState.pageSize"
        @column-change="saveRouteSnapshotColumnConfig"
        :filter-rows="routeSnapshotRows"
        :column-filter-definitions="listColumnFilterDefinitions0"
      >
        <template #actions>
          <div class="text-15px font-600">审批路线快照</div>
        </template>
        <template #table="{ resolveRows, sortColumnAttrs, handleSortChange: handleTemplateSortChange }">
      <el-table
        data-user-table-column-explicit
        data-user-table-key="dcc.controlledFile.detail.routeSnapshot"
        :data="resolveRows(pagedRouteSnapshotRows)"
        border
        :stripe="true"
        :show-overflow-tooltip="true"
        empty-text="暂无路线快照"
        @header-dragend="handleRouteSnapshotHeaderDragend"
        @sort-change="handleTemplateSortChange"
      >
        <el-table-column
          v-if="isRouteSnapshotColumnVisible('stageDisplayName')"
          label="阶段"
          prop="stageDisplayName"
          :width="getRouteSnapshotColumnWidthString('stageDisplayName')"
          :min-width="getRouteSnapshotColumnMinWidthString('stageDisplayName', 240)"
          v-bind="sortColumnAttrs('stageDisplayName')"
        >
          <template #default="{ row }">
            <div class="route-snapshot-summary" data-testid="dcc-detail-route-snapshot-stage">
              <div class="route-snapshot-summary__title">{{ row.stageDisplayName }}</div>
              <div class="route-snapshot-summary__meta">{{ row.stageMetaText }}</div>
            </div>
          </template>
        </el-table-column>
        <el-table-column
          v-if="isRouteSnapshotColumnVisible('candidateText')"
          label="候选摘要"
          prop="candidateText"
          :width="getRouteSnapshotColumnWidthString('candidateText')"
          :min-width="getRouteSnapshotColumnMinWidthString('candidateText', 260)"
          v-bind="sortColumnAttrs('candidateText')"
        >
          <template #default="{ row }">
            <div class="route-snapshot-summary" data-testid="dcc-detail-route-snapshot-candidate">
              <div class="route-snapshot-summary__line">
                <el-tag size="small" type="primary">{{ row.candidateSourceLabel }}</el-tag>
                <span>{{ row.candidateText }}</span>
              </div>
              <div class="route-snapshot-summary__meta">来源：{{ row.candidateSourceLabel }}</div>
            </div>
          </template>
        </el-table-column>
        <el-table-column
          v-if="isRouteSnapshotColumnVisible('approvalRequirementText')"
          label="审批要求"
          prop="approvalRequirementText"
          :width="getRouteSnapshotColumnWidthString('approvalRequirementText')"
          :min-width="getRouteSnapshotColumnMinWidthString('approvalRequirementText', 260)"
          v-bind="sortColumnAttrs('approvalRequirementText')"
        >
          <template #default="{ row }">
            <div class="route-snapshot-summary" data-testid="dcc-detail-route-snapshot-requirement">
              <div class="route-snapshot-summary__line">
                <el-tag :type="row.approvalStatusTagType" size="small">
                  {{ row.approvalStatusLabel }}
                </el-tag>
                <span>{{ row.approveMethodLabel }}</span>
                <span v-if="row.approveRatioText !== '-'">比例 {{ row.approveRatioText }}</span>
              </div>
              <div class="route-snapshot-summary__meta">
                {{ row.approvalProgressText }} 已完成，{{ row.approvalHint }}
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column
          v-if="isRouteSnapshotColumnVisible('resolvedUserNames')"
          label="解析审批人"
          prop="resolvedUserNames"
          :width="getRouteSnapshotColumnWidthString('resolvedUserNames')"
          :min-width="getRouteSnapshotColumnMinWidthString('resolvedUserNames', 260)"
          v-bind="sortColumnAttrs('resolvedUserNames')"
        >
          <template #default="{ row }">
            {{ row.resolvedUserNames }}
          </template>
        </el-table-column>
        <el-table-column
          v-if="isRouteSnapshotColumnVisible('departmentObligationText')"
          label="部门义务"
          prop="departmentObligationText"
          :width="getRouteSnapshotColumnWidthString('departmentObligationText')"
          :min-width="getRouteSnapshotColumnMinWidthString('departmentObligationText', 300)"
          v-bind="sortColumnAttrs('departmentObligationText')"
        >
          <template #default="{ row }">
            <div class="route-snapshot-summary" data-testid="dcc-detail-route-snapshot-obligation">
              <div v-for="obligation in row.departmentObligations" :key="obligation.obligationId || obligation.snapshotId">
                {{ obligation.departmentName || '部门名称未记录' }}
              </div>
              <div v-if="!row.departmentObligations?.length">-</div>
            </div>
          </template>
        </el-table-column>
        <el-table-column
          v-if="isRouteSnapshotColumnVisible('assigneeSnapshotText')"
          label="负责人快照"
          prop="assigneeSnapshotText"
          :width="getRouteSnapshotColumnWidthString('assigneeSnapshotText')"
          :min-width="getRouteSnapshotColumnMinWidthString('assigneeSnapshotText', 360)"
          v-bind="sortColumnAttrs('assigneeSnapshotText')"
        >
          <template #default="{ row }">
            <div class="route-snapshot-summary" data-testid="dcc-detail-route-snapshot-assignee-snapshot">
              <div v-for="obligation in row.departmentObligations" :key="`${obligation.obligationId || obligation.snapshotId}-assignee`">
                {{ obligation.departmentName || '部门名称未记录' }}：{{ obligation.assigneeName || userNameMap.get(obligation.assigneeUserId) || '用户姓名未记录' }}
                <span class="text-12px text-[var(--el-text-color-secondary)]">

                </span>
              </div>
              <div v-if="!row.departmentObligations?.length">-</div>
            </div>
          </template>
        </el-table-column>
      </el-table>
        </template>
      </UnifiedListTemplate>
    </ContentWrap>

    <ContentWrap class="dcc-detail-surface" v-if="isVersionHistoryVisibleToReader(fileDetail?.status)">
      <UnifiedListTemplate
        table-key="dcc.controlledFile.detail.versionHistory"
        data-list-viewport="embedded"
        :query-model="detailListQueryModel"
        :filter-definitions="detailListFilterDefinitions"
        :show-quick-filter="false"
        :quick-filter-state="detailListQuickFilterState"
        :operator-options="detailListOperatorOptions"
        :columns="versionHistoryColumns"
        :column-saving="versionHistoryColumnSaving"
        :total="versionHistoryRows.length"
        v-model:page="versionHistoryListState.pageNo"
        v-model:limit="versionHistoryListState.pageSize"
        @column-change="saveVersionHistoryColumnConfig"
        :filter-rows="versionHistoryRows"
        :column-filter-definitions="listColumnFilterDefinitions1"
      >
        <template #actions>
          <div class="text-15px font-600">版本历史</div>
        </template>
        <template #table="{ resolveRows, sortColumnAttrs, handleSortChange: handleTemplateSortChange }">
      <el-table
        data-user-table-column-explicit
        data-user-table-key="dcc.controlledFile.detail.versionHistory"
        :data="resolveRows(pagedVersionHistoryRows)"
        border
        :stripe="true"
        :show-overflow-tooltip="true"
        empty-text="暂无历史版本"
        @header-dragend="handleVersionHistoryHeaderDragend"
        @sort-change="handleTemplateSortChange"
      >
        <el-table-column
          v-if="isVersionHistoryColumnVisible('title')"
          label="标题"
          prop="title"
          show-overflow-tooltip
          :width="getVersionHistoryColumnWidthString('title')"
          :min-width="getVersionHistoryColumnMinWidthString('title', 220)"
          v-bind="sortColumnAttrs('title')"
        />
        <el-table-column
          v-if="isVersionHistoryColumnVisible('fileNumber')"
          label="文件编号"
          prop="fileNumber"
          :width="getVersionHistoryColumnWidthString('fileNumber')"
          :min-width="getVersionHistoryColumnMinWidthString('fileNumber', 150)"
          v-bind="sortColumnAttrs('fileNumber')"
        />
        <el-table-column
          v-if="isVersionHistoryColumnVisible('versionNo')"
          label="版本"
          align="center"
          prop="versionNo"
          :width="getVersionHistoryColumnWidthString('versionNo', 100)"
          v-bind="sortColumnAttrs('versionNo')"
        ><template #default="{ row }">{{ getDccVersionDisplayText(row.versionNo) }}</template></el-table-column>
        <el-table-column label="本版变更事实" min-width="240">
          <template #default="{ row }">
            <div>{{ revisionChangeLabel(row.revisionChangeType) }}</div>
            <div>文件记录：#{{ row.id }} · 升版尝试：{{ row.revisionAttemptNo ?? '未记录' }}</div>
            <div>返工前驱：{{ row.reworkPredecessorControlledFileId ? `#${row.reworkPredecessorControlledFileId}` : '未记录' }}</div>
            <div>BPM：{{ row.processInstanceId || '未绑定' }}</div>
            <div>文件编制人：{{ row.fileOwnerNicknameSnapshot || '未记录' }} · 账号 {{ row.fileOwnerUserId || '未记录' }}</div>
            <div>来源受控版：{{ getDccVersionDisplayText(row.revisionSourceVersionNo) }}</div>
            <div>送审正文：{{ getDccVersionDisplayText(row.selectedIterationVersionNo) }}</div>
            <div>说明：{{ row.changeDescription || '未记录' }}</div>
          </template>
        </el-table-column>
        <el-table-column
          v-if="isVersionHistoryColumnVisible('changeReasonText')"
          label="升版原因/变更说明"
          prop="changeReasonText"
          show-overflow-tooltip
          :width="getVersionHistoryColumnWidthString('changeReasonText')"
          :min-width="getVersionHistoryColumnMinWidthString('changeReasonText', 220)"
          v-bind="sortColumnAttrs('changeReasonText')"
        >
          <template #default="{ row }">
            <span data-testid="dcc-detail-version-history-change-reason">
              {{ getVersionChangeReasonText(row) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column
          v-if="isVersionHistoryColumnVisible('distributionMedium')"
          label="发放方式"
          prop="distributionMedium"
          :width="getVersionHistoryColumnWidthString('distributionMedium')"
          :min-width="getVersionHistoryColumnMinWidthString('distributionMedium', 140)"
          v-bind="sortColumnAttrs('distributionMedium')"
        >
          <template #default="{ row }">
            {{ getDistributionMediumLabel(row.distributionMedium) }}
          </template>
        </el-table-column>
        <el-table-column
          v-if="isVersionHistoryColumnVisible('sourceTraceText')"
          label="版本来源"
          prop="sourceTraceText"
          show-overflow-tooltip
          :min-width="getVersionHistoryColumnMinWidthString('sourceTraceText', 220)"
        />
        <el-table-column
          v-if="isVersionHistoryColumnVisible('operatorText')"
          label="操作人/时间"
          prop="operatorText"
          show-overflow-tooltip
          :min-width="getVersionHistoryColumnMinWidthString('operatorText', 210)"
        />
        <el-table-column
          v-if="isVersionHistoryColumnVisible('hashText')"
          label="内容哈希"
          prop="hashText"
          show-overflow-tooltip
          :min-width="getVersionHistoryColumnMinWidthString('hashText', 220)"
        />
        <el-table-column
          v-if="isVersionHistoryColumnVisible('approvalResultText')"
          label="审批/发布结果"
          prop="approvalResultText"
          show-overflow-tooltip
          :min-width="getVersionHistoryColumnMinWidthString('approvalResultText', 220)"
        />
        <el-table-column
          v-if="isVersionHistoryColumnVisible('status')"
          label="状态"
          align="center"
          prop="status"
          :width="getVersionHistoryColumnWidthString('status', 120)"
          v-bind="sortColumnAttrs('status')"
        >
          <template #default="{ row }">
            <el-tag :type="getDetailStatusTagType(row.status)">
              {{ getDetailStatusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column
          v-if="isVersionHistoryColumnVisible('publishedTime')"
          label="发布时间"
          align="center"
          prop="publishedTime"
          :width="getVersionHistoryColumnWidthString('publishedTime', 180)"
          v-bind="sortColumnAttrs('publishedTime')"
        >
          <template #default="{ row }">
            {{ formatControlledFileDateTime(row.publishedTime) }}
          </template>
        </el-table-column>
        <el-table-column
          v-if="isVersionHistoryColumnVisible('obsoletedTime')"
          label="作废时间"
          align="center"
          prop="obsoletedTime"
          :width="getVersionHistoryColumnWidthString('obsoletedTime', 180)"
          v-bind="sortColumnAttrs('obsoletedTime')"
        >
          <template #default="{ row }">
            {{ formatControlledFileDateTime(row.obsoletedTime) }}
          </template>
        </el-table-column>
        <el-table-column
          v-if="isVersionHistoryColumnVisible('successorVersionSummary')"
          label="后继版本"
          prop="successorVersionSummary"
          show-overflow-tooltip
          :width="getVersionHistoryColumnWidthString('successorVersionSummary')"
          :min-width="getVersionHistoryColumnMinWidthString('successorVersionSummary', 220)"
          v-bind="sortColumnAttrs('successorVersionSummary')"
        >
          <template #default="{ row }">
            <span data-testid="dcc-detail-version-successor-summary">
              {{ getSuccessorVersionSummary(row) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column
          v-if="isVersionHistoryColumnVisible('operation')"
          label="操作"
          align="center"
          prop="operation"
          :width="getVersionHistoryColumnWidthString('operation', 120)"
        >
          <template #default="{ row }">
            <el-button link type="primary" @click="openHistoryDetail(row.id)">查看详情</el-button>
          </template>
        </el-table-column>
      </el-table>
        </template>
      </UnifiedListTemplate>
    </ContentWrap>

    <ContentWrap class="dcc-detail-surface">
      <UnifiedListTemplate
        table-key="dcc.controlledFile.detail.distributionStatus"
        data-list-viewport="embedded"
        :query-model="detailListQueryModel"
        :filter-definitions="detailListFilterDefinitions"
        :show-quick-filter="false"
        :quick-filter-state="detailListQuickFilterState"
        :operator-options="detailListOperatorOptions"
        :columns="distributionStatusColumns"
        :column-saving="distributionStatusColumnSaving"
        :total="distributionStatusRows.length"
        v-model:page="distributionStatusListState.pageNo"
        v-model:limit="distributionStatusListState.pageSize"
        @column-change="saveDistributionStatusColumnConfig"
        :filter-rows="distributionStatusRows"
        :column-filter-definitions="listColumnFilterDefinitions2"
      >
        <template #actions>
          <div class="mb-12px flex items-center justify-between gap-12px">
            <div class="text-15px font-600">分发状态</div>
            <div class="flex flex-wrap gap-8px">
              <el-button
                plain
                :disabled="!distributionReceiptRows.length"
                @click="handleExportDistributionReceipts"
                v-if="fileDetail?.canEditFile === true"
              >
                <Icon icon="ep:download" class="mr-5px" />
                导出回执
              </el-button>
              <el-button
                plain
                :disabled="!distributionReceiptRows.length"
                @click="handlePrintDistributionReceipts"
                v-if="fileDetail?.canEditFile === true"
              >
                <Icon icon="ep:printer" class="mr-5px" />
                打印回执
              </el-button>
            </div>
          </div>
        </template>
        <template #table="{ resolveRows, sortColumnAttrs, handleSortChange: handleTemplateSortChange }">
          <el-alert
            v-if="fileDetail?.distributionCompleted"
            class="mb-12px"
            data-testid="dcc-detail-distribution-completed"
            :closable="false"
            show-icon
            type="success"
            title="三流程分发节点已完成"
            description="当前版本已完成文控下发节点；本页面暂无逐部门分发表回执数据。"
          />
          <el-table
            data-user-table-column-explicit
            data-user-table-key="dcc.controlledFile.detail.distributionStatus"
            :data="resolveRows(pagedDistributionStatusRows)"
            data-testid="dcc-detail-distribution-section"
            border
            :stripe="true"
            :show-overflow-tooltip="true"
            :empty-text="fileDetail?.distributionCompleted ? '三流程分发节点已完成，暂无逐部门回执数据' : '当前版本暂无分发记录'"
            @header-dragend="handleDistributionStatusHeaderDragend"
            @sort-change="handleTemplateSortChange"
          >
        <el-table-column
          v-if="isDistributionStatusColumnVisible('departmentName')"
          label="部门"
          prop="departmentName"
          :width="getDistributionStatusColumnWidthString('departmentName')"
          :min-width="getDistributionStatusColumnMinWidthString('departmentName', 180)"
          v-bind="sortColumnAttrs('departmentName')"
        >
          <template #default="{ row }">
            {{ row.departmentName }}
          </template>
        </el-table-column>
        <el-table-column
          v-if="isDistributionStatusColumnVisible('recipientText')"
          label="接收人"
          prop="recipientText"
          :width="getDistributionStatusColumnWidthString('recipientText')"
          :min-width="getDistributionStatusColumnMinWidthString('recipientText', 280)"
          v-bind="sortColumnAttrs('recipientText')"
        >
          <template #default="{ row }">
            {{ row.recipientText }}
          </template>
        </el-table-column>
        <el-table-column
          v-if="isDistributionStatusColumnVisible('distributionSummaryText')"
          label="分发摘要"
          prop="distributionSummaryText"
          :width="getDistributionStatusColumnWidthString('distributionSummaryText')"
          :min-width="getDistributionStatusColumnMinWidthString('distributionSummaryText', 300)"
          v-bind="sortColumnAttrs('distributionSummaryText')"
        >
          <template #default="{ row }">
            <div class="detail-distribution-summary" data-testid="dcc-detail-distribution-summary">
              <div class="detail-distribution-summary__line">
                <el-tag :type="getDistributionStatusTagType(row.status)" size="small">
                  {{ getDistributionStatusLabel(row.status, fileDetail) }}
                </el-tag>
                <span class="detail-distribution-summary__medium">
                  {{ getDistributionMediumLabel(row.distributionMedium) }}
                </span>
              </div>
              <div class="detail-distribution-summary__meta">
                发放：{{ getDistributionAckUserSummary(row, userNameMap) }}
              </div>
              <div class="detail-distribution-summary__meta">
                时间：{{ formatControlledFileDateTime(row.acknowledgedAt) }}
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column
          v-if="isDistributionStatusColumnVisible('recoverySummaryText')"
          label="回收摘要"
          prop="recoverySummaryText"
          :width="getDistributionStatusColumnWidthString('recoverySummaryText')"
          :min-width="getDistributionStatusColumnMinWidthString('recoverySummaryText', 260)"
          v-bind="sortColumnAttrs('recoverySummaryText')"
        >
          <template #default="{ row }">
            <div class="detail-recovery-summary" data-testid="dcc-detail-recovery-summary">
              <div class="detail-recovery-summary__meta">
                回收：{{ getDistributionRecoverUserSummary(row) }}
              </div>
              <div class="detail-recovery-summary__meta">
                时间：{{ formatControlledFileDateTime(row.recoveredAt) }}
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column
          v-if="isDistributionStatusColumnVisible('operation')"
          label="操作"
          align="center"
          prop="operation"
          :width="getDistributionStatusColumnWidthString('operation', 300)"
        >
          <template #default="{ row }">
            <el-button v-if="row.distributionMedium === 'PUBLIC_FOLDER' && getCurrentLeaderRecipient(row) && !hasAssignedSigners(row)"
              link type="primary" @click="openReceiptAssignmentDialog(row)">指定签收人</el-button>
            <el-button
              v-if="row.distributionMedium === 'PUBLIC_FOLDER' && getCurrentElectronicReceiptRecipient(row)"
              link
              type="primary"
              :loading="electronicReceiptLoadingRecipientId === getCurrentElectronicReceiptRecipient(row)?.id"
              @click="openElectronicReceiptDialog(row)"
            >
              确认签收
            </el-button>
            <el-button
              v-if="row.distributionMedium === 'PAPER' && row.status !== 'ACKNOWLEDGED' && row.status !== 'RECOVERED'"
              link
              type="primary"
              :loading="paperDistributionAckLoadingId === row.id"
              @click="handleAcknowledgePaperDistribution(row.id)"
            >
              确认纸质发放
            </el-button>
            <el-button
              v-if="row.distributionMedium === 'PAPER' && row.status === 'ACKNOWLEDGED'"
              link
              type="warning"
              :loading="paperDistributionRecoverLoadingId === row.id"
              @click="handleRecoverPaperDistribution(row.id)"
            >
              确认回收
            </el-button>
            <span v-if="!hasDistributionRowAction(row)">-</span>
          </template>
        </el-table-column>
          </el-table>
        </template>
      </UnifiedListTemplate>
    </ContentWrap>

    <ContentWrap class="dcc-detail-surface" data-testid="dcc-controlled-print-records">
      <UnifiedListTemplate
        table-key="dcc.controlledFile.detail.controlledPrintRecords"
        data-list-viewport="embedded"
        :query-model="detailListQueryModel"
        :filter-definitions="detailListFilterDefinitions"
        :show-quick-filter="false"
        :quick-filter-state="detailListQuickFilterState"
        :operator-options="detailListOperatorOptions"
        :columns="controlledPrintRecordColumns"
        :column-saving="controlledPrintRecordColumnSaving"
        :total="controlledPrintRecordRows.length"
        v-model:page="controlledPrintRecordListState.pageNo"
        v-model:limit="controlledPrintRecordListState.pageSize"
        @column-change="saveControlledPrintRecordColumnConfig"
        :filter-rows="controlledPrintRecordRows"
        :column-filter-definitions="listColumnFilterDefinitions3"
      >
        <template #actions>
          <div class="detail-table-header">
            <div>
              <div class="text-15px font-600">受控打印记录</div>
              <div class="mt-4px text-12px text-[var(--el-text-color-secondary)]">
                仅当前受控版本可登记受控打印，打印件需包含打印编号、文件编号、版本、打印人和打印时间。
              </div>
            </div>
            <el-button
              v-if="controlledPrintAllowed"
              v-hasPermi="['dcc:controlled-file:print', 'dcc:controlled-file:edit']"
              type="primary"
              plain
              :loading="controlledPrintDialog.submitting"
              @click="openControlledPrintDialog"
            >
              <Icon icon="ep:printer" class="mr-5px" />
              受控打印
            </el-button>
          </div>
        </template>
        <template #table="{ resolveRows, sortColumnAttrs, handleSortChange: handleTemplateSortChange }">
          <el-alert
            v-if="controlledPrintRecordsError"
            type="error"
            :title="controlledPrintRecordsError"
            show-icon
            :closable="false"
            class="mb-12px"
          />
          <el-table
            ref="controlledPrintRecordsTableRef"
            data-user-table-column-explicit
            data-user-table-key="dcc.controlledFile.detail.controlledPrintRecords"
            :data="resolveRows(pagedControlledPrintRecordRows)"
            :loading="controlledPrintRecordsLoading"
            :row-key="(row) => row.id"
            :row-class-name="getControlledPrintRecordRowClassName"
            border
            :stripe="true"
            :show-overflow-tooltip="true"
            empty-text="当前版本暂无受控打印记录"
            @header-dragend="handleControlledPrintRecordHeaderDragend"
            @sort-change="handleTemplateSortChange"
          >
            <el-table-column
              v-if="isControlledPrintRecordColumnVisible('printNo')"
              label="打印编号"
              prop="printNo"
              show-overflow-tooltip
              :width="getControlledPrintRecordColumnWidthString('printNo')"
              :min-width="getControlledPrintRecordColumnMinWidthString('printNo', 210)"
              v-bind="sortColumnAttrs('printNo')"
            >
              <template #default="{ row }">
                <span :data-controlled-print-record-id="row.id">{{ row.printNo }}</span>
              </template>
            </el-table-column>
            <el-table-column
              v-if="isControlledPrintRecordColumnVisible('fileNumber')"
              label="文件编号"
              prop="fileNumber"
              show-overflow-tooltip
              :width="getControlledPrintRecordColumnWidthString('fileNumber')"
              :min-width="getControlledPrintRecordColumnMinWidthString('fileNumber', 160)"
              v-bind="sortColumnAttrs('fileNumber')"
            />
            <el-table-column
              v-if="isControlledPrintRecordColumnVisible('versionNo')"
              label="版本"
              align="center"
              prop="versionNo"
              :width="getControlledPrintRecordColumnWidthString('versionNo', 100)"
              v-bind="sortColumnAttrs('versionNo')"
            ><template #default="{ row }">{{ getDccVersionDisplayText(row.versionNo) }}</template></el-table-column>
            <el-table-column
              v-if="isControlledPrintRecordColumnVisible('copies')"
              label="份数"
              align="center"
              prop="copies"
              :width="getControlledPrintRecordColumnWidthString('copies', 90)"
              v-bind="sortColumnAttrs('copies')"
            />
            <el-table-column
              v-if="isControlledPrintRecordColumnVisible('copyNumbers')"
              label="副本编号"
              prop="copyNumbers"
              show-overflow-tooltip
              :width="getControlledPrintRecordColumnWidthString('copyNumbers')"
              :min-width="getControlledPrintRecordColumnMinWidthString('copyNumbers', 220)"
              v-bind="sortColumnAttrs('copyNumbers')"
            >
              <template #default="{ row }">
                <span data-testid="dcc-controlled-print-record-copy-nos">
                  {{ row.copyNumbers }}
                </span>
              </template>
            </el-table-column>
            <el-table-column
              v-if="isControlledPrintRecordColumnVisible('purpose')"
              label="打印用途"
              prop="purpose"
              show-overflow-tooltip
              :width="getControlledPrintRecordColumnWidthString('purpose')"
              :min-width="getControlledPrintRecordColumnMinWidthString('purpose', 180)"
              v-bind="sortColumnAttrs('purpose')"
            />
            <el-table-column
              v-if="isControlledPrintRecordColumnVisible('receivingDepartment')"
              label="接收部门"
              prop="receivingDepartment"
              show-overflow-tooltip
              :width="getControlledPrintRecordColumnWidthString('receivingDepartment')"
              :min-width="getControlledPrintRecordColumnMinWidthString('receivingDepartment', 140)"
              v-bind="sortColumnAttrs('receivingDepartment')"
            />
            <el-table-column
              v-if="isControlledPrintRecordColumnVisible('useLocation')"
              label="使用位置"
              prop="useLocation"
              show-overflow-tooltip
              :width="getControlledPrintRecordColumnWidthString('useLocation')"
              :min-width="getControlledPrintRecordColumnMinWidthString('useLocation', 140)"
              v-bind="sortColumnAttrs('useLocation')"
            />
            <el-table-column
              v-if="isControlledPrintRecordColumnVisible('printUserName')"
              label="打印人"
              prop="printUserName"
              show-overflow-tooltip
              :width="getControlledPrintRecordColumnWidthString('printUserName')"
              :min-width="getControlledPrintRecordColumnMinWidthString('printUserName', 180)"
              v-bind="sortColumnAttrs('printUserName')"
            />
            <el-table-column
              v-if="isControlledPrintRecordColumnVisible('printTime')"
              label="打印时间"
              align="center"
              prop="printTime"
              :width="getControlledPrintRecordColumnWidthString('printTime', 180)"
              v-bind="sortColumnAttrs('printTime')"
            >
              <template #default="{ row }">
                {{ formatControlledFileDateTime(row.printTime) }}
              </template>
            </el-table-column>
            <el-table-column
              v-if="isControlledPrintRecordColumnVisible('approvalStatus')"
              label="审批/打印状态"
              align="center"
              prop="approvalStatus"
              :width="getControlledPrintRecordColumnWidthString('approvalStatus', 150)"
              v-bind="sortColumnAttrs('approvalStatus')"
            >
              <template #default="{ row }">
                <el-tag type="success">{{ row.approvalStatusText }}</el-tag>
              </template>
            </el-table-column>
          </el-table>
        </template>
      </UnifiedListTemplate>
    </ContentWrap>

    <ContentWrap class="dcc-detail-surface" data-testid="dcc-detail-training-section">
      <UnifiedListTemplate
        table-key="dcc.controlledFile.detail.trainingStatus"
        data-list-viewport="embedded"
        :query-model="detailListQueryModel"
        :filter-definitions="detailListFilterDefinitions"
        :show-quick-filter="false"
        :quick-filter-state="detailListQuickFilterState"
        :operator-options="detailListOperatorOptions"
        :columns="trainingStatusColumns"
        :column-saving="trainingStatusColumnSaving"
        :total="trainingStatusRows.length"
        v-model:page="trainingStatusListState.pageNo"
        v-model:limit="trainingStatusListState.pageSize"
        @column-change="saveTrainingStatusColumnConfig"
        :filter-rows="trainingStatusRows"
        :column-filter-definitions="listColumnFilterDefinitions4"
      >
        <template #actions>
          <div class="flex items-center gap-12px">
            <div class="text-15px font-600">培训状态</div>
            <el-tag v-if="pendingTrainingAssignments.length" type="warning">
              当前用户待确认 {{ pendingTrainingAssignments.length }} 项
            </el-tag>
          </div>
        </template>
        <template #table="{ resolveRows, sortColumnAttrs, handleSortChange: handleTemplateSortChange }">
          <div class="detail-training-overview" data-testid="dcc-detail-training-completion-overview">
            <div class="detail-training-overview__item">
              <div class="detail-training-overview__label">完成进度</div>
              <div class="detail-training-overview__value">{{ trainingCompletionSummary.completionText }}</div>
            </div>
            <div class="detail-training-overview__item">
              <div class="detail-training-overview__label">最近确认时间</div>
              <div class="detail-training-overview__value">
                {{ trainingCompletionSummary.latestAcknowledgedAtText }}
              </div>
            </div>
            <div
              class="detail-training-overview__item detail-training-overview__item--wide"
              data-testid="dcc-detail-training-pending-users"
            >
              <div class="detail-training-overview__label">未完成人员</div>
              <div class="detail-training-overview__value">
                {{ trainingCompletionSummary.pendingNamesText }}
              </div>
            </div>
          </div>
          <el-alert
            v-if="fileDetail?.needTraining && fileDetail?.trainingRecordAvailable"
            class="mb-12px"
            data-testid="dcc-detail-training-record-evidence"
            :closable="false"
            show-icon
            type="success"
            title="三流程培训记录已上传"
            :description="`证据文件：${fileDetail.trainingRecordFileName || '已绑定文件'}`"
          />
          <el-table
            data-user-table-column-explicit
            data-user-table-key="dcc.controlledFile.detail.trainingStatus"
            :data="resolveRows(pagedTrainingStatusRows)"
            border
            :stripe="true"
            :show-overflow-tooltip="true"
            :empty-text="fileDetail?.needTraining && fileDetail?.trainingRecordAvailable ? '三流程培训记录已上传，见上方证据' : '当前版本暂无培训记录'"
            @header-dragend="handleTrainingStatusHeaderDragend"
            @sort-change="handleTemplateSortChange"
          >
            <el-table-column
              v-if="isTrainingStatusColumnVisible('departmentName')"
              label="部门"
              prop="departmentName"
              :width="getTrainingStatusColumnWidthString('departmentName')"
              :min-width="getTrainingStatusColumnMinWidthString('departmentName', 180)"
              v-bind="sortColumnAttrs('departmentName')"
            >
              <template #default="{ row }">
                {{ row.departmentName }}
              </template>
            </el-table-column>
            <el-table-column
              v-if="isTrainingStatusColumnVisible('traineeName')"
              label="受训人"
              prop="traineeName"
              :width="getTrainingStatusColumnWidthString('traineeName')"
              :min-width="getTrainingStatusColumnMinWidthString('traineeName', 220)"
              v-bind="sortColumnAttrs('traineeName')"
            >
              <template #default="{ row }">
                {{ row.traineeName }}
              </template>
            </el-table-column>
            <el-table-column
              v-if="isTrainingStatusColumnVisible('trainingSummaryText')"
              label="培训摘要"
              prop="trainingSummaryText"
              :width="getTrainingStatusColumnWidthString('trainingSummaryText')"
              :min-width="getTrainingStatusColumnMinWidthString('trainingSummaryText', 360)"
              v-bind="sortColumnAttrs('trainingSummaryText')"
            >
              <template #default="{ row }">
                <div class="detail-training-summary">
                  <div class="detail-training-summary__line">
                    <el-tag :type="row.trainingSummary.statusTagType" size="small">
                      {{ row.trainingSummary.statusLabel }}
                    </el-tag>
                    <span class="detail-training-summary__progress">
                      {{ row.trainingSummary.progressText }}
                    </span>
                  </div>
                  <div class="detail-training-summary__line">
                    <el-tag :type="row.trainingSummary.eligibilityTagType" size="small">
                      {{ row.trainingSummary.eligibilityLabel }}
                    </el-tag>
                    <el-tag :type="row.trainingSummary.departmentStatusTagType" size="small">
                      部门：{{ row.trainingSummary.departmentStatusLabel }}
                    </el-tag>
                    <span class="detail-training-summary__time">
                      确认：{{ row.trainingSummary.acknowledgedAtText }}
                    </span>
                  </div>
                </div>
              </template>
            </el-table-column>
          </el-table>
        </template>
      </UnifiedListTemplate>
    </ContentWrap>
    </template>

    <template v-if="showSignatureTraceSections">
    <ContentWrap class="dcc-detail-surface" data-testid="dcc-detail-signature-trace-section" data-source="fileDetail?.signatureSummaries">
      <UnifiedListTemplate
        table-key="dcc.controlledFile.detail.signatureTrace"
        data-list-viewport="embedded"
        :query-model="detailListQueryModel"
        :filter-definitions="detailListFilterDefinitions"
        :show-query-form="false"
        :show-quick-filter="false"
        :quick-filter-state="detailListQuickFilterState"
        :operator-options="detailListOperatorOptions"
        :columns="signatureTraceColumns"
        :total="signatureTraceRows.length"
        v-model:page="signatureTraceListState.pageNo"
        v-model:limit="signatureTraceListState.pageSize"
        :filter-rows="signatureTraceRows"
      >
        <template #table="{ resolveRows, sortColumnAttrs, handleSortChange: handleTemplateSortChange }">
          <el-table
            data-user-table-column-explicit
            data-user-table-key="dcc.controlledFile.detail.signatureTrace"
            :data="resolveRows(pagedSignatureTraceRows)"
            border
            :stripe="true"
            :show-overflow-tooltip="true"
            empty-text="暂无签核追溯记录"
            @header-dragend="handleSignatureTraceHeaderDragend"
            @sort-change="handleTemplateSortChange"
          >
            <el-table-column
              v-if="isSignatureTraceColumnVisible('traceRole')"
              label="角色"
              prop="traceRole"
              :width="getSignatureTraceColumnWidthString('traceRole')"
              :min-width="getSignatureTraceColumnMinWidthString('traceRole', 120)"
              v-bind="sortColumnAttrs('traceRole')"
            />
            <el-table-column
              v-if="isSignatureTraceColumnVisible('actorName')"
              label="上传人 / 四级审批人"
              prop="actorName"
              show-overflow-tooltip
              :width="getSignatureTraceColumnWidthString('actorName')"
              :min-width="getSignatureTraceColumnMinWidthString('actorName', 220)"
              v-bind="sortColumnAttrs('actorName')"
            />
            <el-table-column
              v-if="isSignatureTraceColumnVisible('approvalCommentText')"
              label="审批意见"
              prop="approvalCommentText"
              show-overflow-tooltip
              :width="getSignatureTraceColumnWidthString('approvalCommentText')"
              :min-width="getSignatureTraceColumnMinWidthString('approvalCommentText', 220)"
              v-bind="sortColumnAttrs('approvalCommentText')"
            />
            <el-table-column
              v-if="isSignatureTraceColumnVisible('signedAtText')"
              label="实际完成时间"
              align="center"
              prop="signedAtText"
              :width="getSignatureTraceColumnWidthString('signedAtText', 180)"
              v-bind="sortColumnAttrs('signedAtText')"
            >
              <template #default="{ row }">
                <SignatureTimeLink v-if="row.signature" :signature-id="row.signature.id" :signer="row.actorName"
                  :signed-at="row.signature.signedAt" :completed-at="row.signature.businessOccurredAt ?? row.signature.signedAt" />
                <span v-else>{{ row.signedAtText }}</span>
              </template>
            </el-table-column>
            <el-table-column
              v-if="isSignatureTraceColumnVisible('signatureModeText')"
              label="签名方式"
              align="center"
              prop="signatureModeText"
              :width="getSignatureTraceColumnWidthString('signatureModeText', 140)"
              v-bind="sortColumnAttrs('signatureModeText')"
            />
            <el-table-column
              v-if="isSignatureTraceColumnVisible('evidenceStatusText')"
              label="证据状态"
              align="center"
              prop="evidenceStatusText"
              :width="getSignatureTraceColumnWidthString('evidenceStatusText', 140)"
              v-bind="sortColumnAttrs('evidenceStatusText')"
            />
            <el-table-column
              v-if="isSignatureTraceColumnVisible('fileHashText')"
              label="文件哈希"
              prop="fileHashText"
              show-overflow-tooltip
              :width="getSignatureTraceColumnWidthString('fileHashText')"
              :min-width="getSignatureTraceColumnMinWidthString('fileHashText', 160)"
              v-bind="sortColumnAttrs('fileHashText')"
            />
            <el-table-column
              v-if="isSignatureTraceColumnVisible('fileEvidenceText')"
              label="盖章文件 / 发布文件证据"
              prop="fileEvidenceText"
              show-overflow-tooltip
              :width="getSignatureTraceColumnWidthString('fileEvidenceText')"
              :min-width="getSignatureTraceColumnMinWidthString('fileEvidenceText', 260)"
              v-bind="sortColumnAttrs('fileEvidenceText')"
            >
              <template #default="{ row }">
                <div class="trace-file-evidence">
                  <span>{{ row.fileEvidenceText }}</span>
                  <el-button
                    v-if="row.hasFileEvidence"
                    link
                    type="primary"
                    data-testid="dcc-signature-trace-file-evidence"
                    @click="openTraceFileEvidence(row)"
                  >
                    查看盖章/发布文件
                  </el-button>
                </div>
              </template>
            </el-table-column>
          </el-table>
        </template>
      </UnifiedListTemplate>
    </ContentWrap>

    <ContentWrap class="dcc-detail-surface" data-testid="dcc-detail-signature-section">
      <div class="mb-12px text-15px font-600">签名留痕</div>
      <el-alert
        v-if="dccSignatureEvidenceError"
        class="mb-12px"
        type="warning"
        show-icon
        :closable="false"
        :title="dccSignatureEvidenceError"
      />
      <el-table
        v-loading="dccSignatureEvidenceLoading"
        data-user-table-column-explicit
        data-user-table-key="dcc.controlledFile.detail.signatureEvidence"
        :data="dccSignatureEvidenceList"
        empty-text="暂无签名记录"
        @header-dragend="handleDccSignatureEvidenceHeaderDragend"
      >
        <el-table-column v-if="isDccSignatureEvidenceColumnVisible('versionNo')" label="版本" prop="versionNo" align="center" :width="getDccSignatureEvidenceColumnWidthString('versionNo', 110)">
          <template #default="{ row }">
            {{ getDccVersionDisplayText(row.versionNo) }}
          </template>
        </el-table-column>
        <el-table-column v-if="isDccSignatureEvidenceColumnVisible('signer')" label="签名人" prop="signer" :min-width="getDccSignatureEvidenceColumnMinWidthString('signer', 220)">
          <template #default="{ row }">
            <div>{{ getSignatureActorSummary(row) }}</div>
            <div class="signature-snapshot-muted">
              {{ row.actorUsernameSnapshot || '旧版证据未记录' }}
            </div>
          </template>
        </el-table-column>
        <el-table-column v-if="isDccSignatureEvidenceColumnVisible('departmentPost')" label="部门/岗位" prop="departmentPost" :min-width="getDccSignatureEvidenceColumnMinWidthString('departmentPost', 190)">
          <template #default="{ row }">
            <div>{{ formatSignatureSnapshotValue(row.actorDeptNameSnapshot) }}</div>
            <div class="signature-snapshot-muted">
              {{ formatSignatureSnapshotValue(row.actorPostNamesSnapshot) }}
            </div>
          </template>
        </el-table-column>
        <el-table-column v-if="isDccSignatureEvidenceColumnVisible('role')" label="角色" prop="role" :min-width="getDccSignatureEvidenceColumnMinWidthString('role', 150)">
          <template #default="{ row }">
            {{ formatSignatureSnapshotValue(row.actorRoleNamesSnapshot) }}
          </template>
        </el-table-column>
        <el-table-column v-if="isDccSignatureEvidenceColumnVisible('action')" label="动作" prop="action" align="center" :width="getDccSignatureEvidenceColumnWidthString('action', 120)">
          <template #default="{ row }">
            {{ getSignatureActionLabel(row.taskActionResult) }}
          </template>
        </el-table-column>
        <el-table-column v-if="isDccSignatureEvidenceColumnVisible('meaning')" label="签名含义" prop="meaning" align="center" :width="getDccSignatureEvidenceColumnWidthString('meaning', 140)">
          <template #default="{ row }">
            <el-tag size="small" type="primary">
              {{ getSignatureMeaningLabel(row.meaningCode) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="isDccSignatureEvidenceColumnVisible('purpose')" label="签名目的" prop="purpose" :min-width="getDccSignatureEvidenceColumnMinWidthString('purpose', 150)">
          <template #default="{ row }">
            {{ getSignatureMeaningLabel(row.signaturePurpose || row.meaningCode) }}
          </template>
        </el-table-column>
        <el-table-column
          v-if="isDccSignatureEvidenceColumnVisible('authorizationBasis')"
          prop="authorizationBasis"
          label="权限依据"
          min-width="240"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ formatSignatureSnapshotValue(row.authorizationBasis) }}
          </template>
        </el-table-column>
        <el-table-column
          v-if="isDccSignatureEvidenceColumnVisible('signatureMode')"
          label="签名方式"
          align="center"
          width="120"
          prop="signatureMode"
        />
        <el-table-column
          v-if="isDccSignatureEvidenceColumnVisible('sourceFileHash')"
          prop="sourceFileHash"
          label="源文件 hash"
          align="center"
          width="150"
        >
          <template #default="{ row }">
            <span class="signature-hash">{{ formatSignatureHashShort(row.sourceFileHashShort) }}</span>
          </template>
        </el-table-column>
        <el-table-column v-if="isDccSignatureEvidenceColumnVisible('controlledCopy')" label="受控副本" prop="controlledCopy" align="center" :width="getDccSignatureEvidenceColumnWidthString('controlledCopy', 130)">
          <template #default="{ row }">
            <el-tag :type="getControlledCopyHashStatusTagType(row.controlledCopyHashStatus)" size="small">
              {{ getControlledCopyHashStatusLabel(row.controlledCopyHashStatus) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column
          v-if="isDccSignatureEvidenceColumnVisible('controlledCopyHash')"
          prop="controlledCopyHash"
          label="副本 hash"
          align="center"
          width="150"
        >
          <template #default="{ row }">
            <span class="signature-hash">{{ formatSignatureHashShort(row.controlledCopyHashShort) }}</span>
          </template>
        </el-table-column>
        <el-table-column v-if="isDccSignatureEvidenceColumnVisible('evidenceStatus')" label="证据状态" prop="evidenceStatus" align="center" :width="getDccSignatureEvidenceColumnWidthString('evidenceStatus', 120)">
          <template #default="{ row }">
            <el-tag :type="getSignatureEvidenceStatusTagType(row.evidenceStatus)" size="small">
              {{ getSignatureEvidenceStatusLabel(row.evidenceStatus) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column
          v-if="isDccSignatureEvidenceColumnVisible('evidenceHash')"
          prop="evidenceHash"
          label="证据 hash"
          align="center"
          width="150"
        >
          <template #default="{ row }">
            <span class="signature-hash">{{ formatSignatureHashShort(row.evidenceHashShort) }}</span>
          </template>
        </el-table-column>
        <el-table-column v-if="isDccSignatureEvidenceColumnVisible('comment')" label="签名意见" :min-width="getDccSignatureEvidenceColumnMinWidthString('comment', 240)" prop="comment" show-overflow-tooltip>
          <template #default="{ row }">{{ getDccSignatureOpinionLabel(row.comment) }}</template>
        </el-table-column>
        <el-table-column v-if="isDccSignatureEvidenceColumnVisible('signedAt')" label="实际完成时间" prop="signedAt" align="center" :width="getDccSignatureEvidenceColumnWidthString('signedAt', 180)">
          <template #default="{ row }">
            <SignatureTimeLink :signature-id="row.id" :signer="row.actorNicknameSnapshot" :signed-at="row.signedAt"
                :completed-at="row.businessOccurredAt ?? row.signedAt" />
          </template>
        </el-table-column>
      </el-table>
      <Pagination
        :total="dccSignatureEvidenceTotal"
        v-model:page="dccSignatureEvidenceQueryParams.pageNo"
        v-model:limit="dccSignatureEvidenceQueryParams.pageSize"
        @pagination="loadDccSignatureEvidenceList"
      />
    </ContentWrap>
    </template>

    </template>
    <el-dialog
      v-model="applicantTrainingRecordDialog.visible"
      title="上传培训记录"
      width="520px"
      :close-on-click-modal="!applicantTrainingRecordDialog.submitting"
      :close-on-press-escape="!applicantTrainingRecordDialog.submitting"
      :show-close="!applicantTrainingRecordDialog.submitting"
      destroy-on-close
    >
      <el-alert
        v-if="applicantTrainingRecordDialog.submitting"
        :closable="false"
        class="mb-16px"
        show-icon
        type="info"
        title="正在提交培训记录并完成受控文件处理，请等待结果，勿重复提交。"
      />
      <el-alert
        v-if="applicantTrainingRecordDialog.inlineError"
        :closable="false"
        class="mb-16px"
        show-icon
        type="error"
        :title="applicantTrainingRecordDialog.inlineError"
      />
      <el-form label-width="96px">
        <el-form-item label="培训记录" :error="applicantTrainingRecordDialog.fieldErrors.trainingRecordUploadTicket">
          <div class="w-full">
            <el-upload
              ref="applicantTrainingRecordUploadRef"
              action="#"
              :auto-upload="false"
              :disabled="applicantTrainingRecordDialog.submitting || applicantTrainingRecordDialog.uploading"
              :limit="1"
              :file-list="applicantTrainingRecordFileList"
              :on-change="handleApplicantTrainingRecordChange"
              :before-remove="handleBeforeApplicantTrainingRecordRemove"
              :on-remove="handleApplicantTrainingRecordRemove"
              :on-exceed="handleApplicantTrainingRecordExceed"
            >
              <el-button plain :loading="applicantTrainingRecordDialog.uploading">
                <Icon icon="ep:upload" class="mr-5px" />
                选择文件
              </el-button>
            </el-upload>
            <div
              v-if="applicantTrainingRecordDialog.file"
              class="mt-8px text-13px text-[var(--el-text-color-secondary)]"
            >
              {{ applicantTrainingRecordDialog.file.fileName }}
            </div>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="applicantTrainingRecordDialog.submitting" @click="closeApplicantTrainingRecordDialog">取消</el-button>
        <el-button
          type="primary"
          :loading="applicantTrainingRecordDialog.submitting"
          @click="submitApplicantTrainingRecordDialog"
        >
          确认上传
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="receiptAssignmentDialog.visible" title="指定签收人" width="min(760px, calc(100vw - 32px))" destroy-on-close>
      <el-alert v-if="receiptAssignmentDialog.inlineError" type="error" :closable="false" show-icon
        :title="receiptAssignmentDialog.inlineError" class="mb-16px" />
      <p class="text-13px text-[var(--el-text-color-secondary)]">从本部门及下属部门（含小组）选择具体人员；部门名称用于区分人员。</p>
      <el-form-item label="签收人" required>
        <el-select v-model="receiptAssignmentDialog.userIds" multiple filterable class="w-full"
          collapse-tags collapse-tags-tooltip :loading="receiptAssignmentDialog.loadingOptions" placeholder="搜索姓名或部门，选择一名或多名人员">
          <el-option v-for="user in receiptAssignmentDialog.options" :key="user.id" :label="`${user.name}（${user.departmentName}）`" :value="user.id">
            <div class="flex items-center justify-between gap-20px"><span>{{ user.name }}</span><small class="text-[var(--el-text-color-secondary)]">{{ user.departmentName }}</small></div>
          </el-option>
        </el-select>
      </el-form-item>
      <template #footer>
        <el-button type="primary" :loading="receiptAssignmentDialog.submitting" @click="submitReceiptAssignment">确认指定</el-button>
        <el-button :disabled="receiptAssignmentDialog.submitting" @click="receiptAssignmentDialog.visible = false">取消</el-button>
      </template>
    </el-dialog>

    <ElectronicSignatureDialog
      v-model="actionDialog.visible"
      class="dcc-signature-dialog"
      :title="actionDialogTitle"
      width="min(640px, calc(100vw - 32px))"
      :close-on-click-modal="!actionDialog.submitting"
      :close-on-press-escape="!actionDialog.submitting"
      :show-close="!actionDialog.submitting"
      v-model:credential="actionDialog.form.password"
      :signature="actionFields"
      :confirm-action="submitActionDialog"
      :loading="actionDialog.submitting"
      :input-attrs="{ 'name': 'dcc-actionDialog-signature-password' }"
      :field-error="actionDialog.fieldErrors.password"
    >
      <el-alert
        v-if="actionDialog.inlineError"
        :closable="false"
        class="mb-16px"
        show-icon
        type="error"
        :title="actionDialog.inlineError"
      />
      <div
        v-if="actionDialog.mode === 'approve' && !isExternalReviewProcess"
        data-testid="dcc-task-action-readiness"
        class="mb-16px"
      >
        <el-alert
          v-if="taskActionReadiness.loading"
          type="info"
          :closable="false"
          show-icon
          title="正在校验审批条件"
        />
        <el-alert
          v-else-if="taskActionReadiness.error"
          type="error"
          :closable="false"
          show-icon
          :title="taskActionReadiness.error"
        />
        <el-alert
          v-else-if="!taskActionReadiness.ready"
          type="error"
          :closable="false"
          show-icon
          :title="taskActionReadiness.finalApproval ? '最终批准条件尚未就绪' : '当前审批条件尚未就绪'"
        >
          <template #default>
            <ul class="detail-readiness-blockers">
              <li v-for="blocker in taskActionReadiness.blockers" :key="blocker.reasonCode">
                {{ blocker.message }}
              </li>
            </ul>
          </template>
        </el-alert>
        <el-alert
          v-else-if="taskActionReadiness.finalApproval"
          type="success"
          :closable="false"
          show-icon
          title="最终批准条件已就绪"
        />
      </div>
      <section class="action-signature-file" aria-label="文件摘要">
        <div class="action-signature-file__heading">
          <Icon icon="ep:document" :size="32" class="action-signature-file__icon" aria-hidden="true" />
          <span class="action-signature-file__name">{{ fileDetail?.fileName }}</span>
        </div>
        <dl class="action-signature-file__facts">
          <div><dt>文件编号</dt><dd>{{ fileDetail?.fileNumber || '-' }}</dd></div>
          <div><dt>版本</dt><dd>{{ getDccVersionDisplayText(fileDetail?.versionNo) }}</dd></div>
          <div class="action-signature-file__signer"><dt>签名人</dt><dd>{{ currentSignerLabel }}</dd></div>
        </dl>
      </section>

      <div class="action-signature-flow" :class="{ 'action-signature-flow--reject': actionDialog.mode === 'reject' }">
        <strong>提交后流转</strong>
        <span>{{ actionDialogSubmitFlowText }}</span>
      </div>
      <el-form label-width="136px" label-position="left" :disabled="actionDialog.submitting">
        <el-form-item
          :label="actionDialog.mode === 'reject' ? '驳回原因（必填）' : '审批意见（选填）'"
          :required="actionDialog.mode === 'reject'"
          :error="actionDialog.fieldErrors.reason"
        >
          <el-input
            v-model="actionDialog.form.reason"
            :autosize="{ minRows: 3, maxRows: 6 }"
            :placeholder="actionDialog.mode === 'reject' ? '请填写具体的驳回原因，便于申请人修改' : '请输入审批意见'"
            type="textarea"
          />
        </el-form-item>

        <template v-if="shouldCollectFourthNodeFiles">
          <el-form-item label="盖章 PDF" :error="actionDialog.fieldErrors.stampedPdfUploadTicket">
            <div class="w-full">
              <el-upload
                ref="stampedPdfUploadRef"
                action="#"
                accept=".pdf,application/pdf"
                :auto-upload="false"
                :limit="1"
                :file-list="stampedPdfFileList"
                :on-change="handleStampedPdfChange"
                :before-remove="handleBeforeStampedPdfRemove"
                :on-remove="handleStampedPdfRemove"
                :on-exceed="handleStampedPdfExceed"
              >
                <el-button plain :loading="fourthNodeUpload.stampedLoading">
                  <Icon icon="ep:document" class="mr-5px" />
                  选择 PDF
                </el-button>
              </el-upload>
              <div v-if="fourthNodeUpload.stampedPdf" class="mt-8px text-13px text-[var(--el-text-color-secondary)]">
                {{ fourthNodeUpload.stampedPdf.fileName }}
              </div>
            </div>
          </el-form-item>
          <el-form-item label="存入路径确认" :error="actionDialog.fieldErrors.confirmedDirectoryId">
            <el-tree-select
              v-model="fourthNodeUpload.confirmedDirectoryId"
              class="!w-full"
              data-testid="dcc-doc-control-confirmed-directory"
              :data="docControlDirectoryTreeOptions"
              :loading="docControlDirectoryTreeLoading"
              node-key="id"
              :props="docControlDirectoryTreeProps"
              clearable
              filterable
              check-strictly
              placeholder="请选择存入路径"
              @change="clearActionDialogFieldError('confirmedDirectoryId')"
            />
          </el-form-item>
          <el-form-item label="文件下发范围" :error="actionDialog.fieldErrors.selectedDistributionScopes">
            <div class="w-full">
              <el-tree-select
                v-model="selectedDistributionDepartmentIds"
                class="!w-full"
                data-testid="dcc-doc-control-distribution-departments"
                :data="departmentTreeOptions"
                node-key="id"
                :props="departmentTreeProps"
                multiple
                clearable
                filterable
                check-strictly
                collapse-tags
                collapse-tags-tooltip
                placeholder="请选择下发部门"
              />
              <div
                v-if="fourthNodeUpload.selectedDistributionScopes.length"
                class="mt-8px flex flex-col gap-8px"
              >
                <div
                  v-for="scope in fourthNodeUpload.selectedDistributionScopes"
                  :key="scope.departmentId"
                  class="flex items-center gap-8px text-13px"
                >
                  <span class="min-w-120px text-[var(--el-text-color-secondary)]">
                    {{ deptNameMap.get(scope.departmentId) || '部门名称未记录' }}
                  </span>
                  <el-select
                    v-model="scope.distributionMedium"
                    class="!w-160px"
                    placeholder="请选择下发介质"
                    @change="clearActionDialogFieldError('selectedDistributionScopes')"
                  >
                    <el-option
                      v-for="option in docControlDistributionMediumOptions"
                      :key="option.value"
                      :label="option.label"
                      :value="option.value"
                    />
                  </el-select>
                </div>
              </div>
            </div>
          </el-form-item>
        </template>
        <template v-if="shouldCollectExternalReviewConclusion">
          <el-form-item label="评审结论" :error="actionDialog.fieldErrors.reviewConclusion">
            <el-select v-model="externalReviewAction.reviewConclusion" class="!w-full" placeholder="请选择评审结论">
              <el-option label="接收" value="ACCEPTED" />
              <el-option label="带意见接收" value="ACCEPTED_WITH_NOTES" />
              <el-option label="不接收" value="REJECTED" />
            </el-select>
          </el-form-item>
          <el-form-item label="输出文件" :error="actionDialog.fieldErrors.outputUploadTicket">
            <div class="w-full">
              <el-upload
                ref="externalOutputUploadRef"
                action="#"
                accept=".doc,.docx,.xls,.xlsx,.dwg,.sldprt,.sldasm,.slddrw"
                :auto-upload="false"
                :limit="1"
                :file-list="externalOutputFileList"
                :on-change="handleExternalOutputFileChange"
                :before-remove="handleBeforeExternalOutputFileRemove"
                :on-remove="handleExternalOutputFileRemove"
              >
                <el-button plain :loading="externalReviewAction.outputLoading">
                  <Icon icon="ep:upload" class="mr-5px" />
                  选择输出文件
                </el-button>
              </el-upload>
              <div v-if="externalReviewAction.outputFile" class="mt-8px text-13px text-[var(--el-text-color-secondary)]">
                {{ externalReviewAction.outputFile.fileName }}
              </div>
            </div>
          </el-form-item>
          <el-form-item label="结论说明">
            <el-input
              v-model="externalReviewAction.conclusionComment"
              :autosize="{ minRows: 3, maxRows: 6 }"
              placeholder="请输入评审结论说明"
              type="textarea"
            />
          </el-form-item>
        </template>
      </el-form>
      <template #footer="{ confirm }">
        <el-button :type="actionDialog.mode === 'reject' ? 'danger' : 'primary'" :class="{ 'action-signature-confirm--approve': actionDialog.mode === 'approve' }" :loading="actionDialog.submitting" @click="confirm">
          {{ actionDialog.submitting ? '提交中' : actionDialog.mode === 'reject' ? '确认驳回并签名' : '确认批准并签名' }}
        </el-button>
        <el-button :disabled="actionDialog.submitting" @click="closeActionDialog">取消</el-button>
      </template>
    </ElectronicSignatureDialog>

    <ElectronicSignatureDialog
      v-model="taskActionDialog.visible"
      :close-on-click-modal="!taskActionDialog.submitting"
      :close-on-press-escape="!taskActionDialog.submitting"
      :show-close="!taskActionDialog.submitting"
      class="dcc-signature-dialog"
      :title="taskActionDialogTitle"
      width="560px"
      v-model:credential="taskActionDialog.form.password"
      :signature="taskFields"
      :confirm-action="submitTaskActionDialog"
      :loading="taskActionDialog.submitting"
      :input-attrs="{ 'name': 'dcc-taskActionDialog-signature-password' }"
      :field-error="taskActionDialog.fieldErrors.password"
    >
      <el-alert
        v-if="taskActionDialog.inlineError"
        :closable="false"
        class="mb-16px"
        show-icon
        type="error"
        :title="taskActionDialog.inlineError"
      />
      <el-form label-width="136px" label-position="left" :disabled="taskActionDialog.submitting">
        <el-form-item
          v-if="taskActionDialog.mode === 'return'"
          label="回退节点"
          :error="taskActionDialog.fieldErrors.targetTaskDefinitionKey"
        >
          <el-select
            v-model="taskActionDialog.form.targetTaskDefinitionKey"
            class="!w-full"
            placeholder="请选择回退节点"
          >
            <el-option
              v-for="item in returnTargetOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item
          v-if="taskActionDialog.mode === 'transfer'"
          label="转办人"
          :error="taskActionDialog.fieldErrors.assigneeUserId"
        >
          <UserSelectV2
            v-model="taskActionDialog.form.assigneeUserId"
            class="!w-full"
            placeholder="请选择转办人"
          />
        </el-form-item>
        <template v-if="taskActionDialog.mode === 'sign'">
          <el-form-item label="加签方式">
            <el-radio-group v-model="taskActionDialog.form.signType">
              <el-radio-button label="before">前加签</el-radio-button>
              <el-radio-button label="after">后加签</el-radio-button>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="加签人" :error="taskActionDialog.fieldErrors.userIds">
            <UserSelectV2
              v-model="taskActionDialog.form.userIds"
              class="!w-full"
              :multiple="true"
              placeholder="请选择加签人"
            />
          </el-form-item>
        </template>
        <el-form-item label="处理意见" required :error="taskActionDialog.fieldErrors.reason">
          <el-input
            v-model="taskActionDialog.form.reason"
            :autosize="{ minRows: 3, maxRows: 6 }"
            placeholder="请输入处理意见"
            type="textarea"
          />
        </el-form-item>
      </el-form>
      <template #footer="{ confirm }">
        <el-button type="primary" :loading="taskActionDialog.submitting" @click="confirm">
          确认签名
        </el-button>
        <el-button :disabled="taskActionDialog.submitting" @click="closeTaskActionDialog">取消</el-button>
      </template>
    </ElectronicSignatureDialog>

    <el-dialog
      v-model="paperDistributionIssueDialog.visible"
      title="纸质发放登记"
      width="560px"
      destroy-on-close
    >
      <el-alert
        v-if="paperDistributionIssueDialog.inlineError"
        :closable="false"
        class="mb-16px"
        show-icon
        type="error"
        :title="paperDistributionIssueDialog.inlineError"
      />
      <el-form label-width="112px">
        <el-form-item label="纸质接收人" :error="paperDistributionIssueDialog.fieldErrors.recipientUserIds">
          <UserSelectV2
            v-model="paperDistributionIssueDialog.form.recipientUserIds"
            class="!w-full"
            :multiple="true"
            placeholder="请选择纸质接收人"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="closePaperDistributionIssueDialog">取消</el-button>
        <el-button
          type="primary"
          :loading="paperDistributionIssueDialog.submitting"
          @click="submitPaperDistributionIssueDialog"
        >
          确认发放
        </el-button>
      </template>
    </el-dialog>

    <ElectronicSignatureDialog
      v-model="electronicReceiptDialog.visible"
      :close-on-click-modal="!electronicReceiptDialog.submitting"
      :close-on-press-escape="!electronicReceiptDialog.submitting"
      :show-close="!electronicReceiptDialog.submitting"
      class="dcc-signature-dialog"
      title="电子发放签收"
      width="520px"
      v-model:credential="electronicReceiptDialog.form.password"
      :signature="receiptFields"
      :confirm-action="submitElectronicReceiptDialog"
      :loading="electronicReceiptDialog.submitting"
      :blocked="isElectronicReceiptConfirmDisabled"
      :input-attrs="{ 'name': 'dcc-electronicReceiptDialog-signature-password' }"
      :field-error="electronicReceiptDialog.fieldErrors.password"
    >
      <el-alert
        v-if="electronicReceiptDialog.inlineError"
        :closable="false"
        class="mb-16px"
        show-icon
        type="error"
        :title="electronicReceiptDialog.inlineError"
      />
      <el-form label-width="136px" label-position="left" :disabled="electronicReceiptDialog.submitting">
        <el-form-item label="签收意见">
          <el-input
            v-model="electronicReceiptDialog.form.comment"
            :autosize="{ minRows: 3, maxRows: 6 }"
            maxlength="1000"
            placeholder="请输入签收意见（选填）"
            show-word-limit
            type="textarea"
          />
        </el-form-item>
      </el-form>
      <template #footer="{ confirm }">
        <el-button
          type="primary"
          :disabled="isElectronicReceiptConfirmDisabled"
          :loading="electronicReceiptDialog.submitting"
          @click="confirm"
        >
          <template v-if="electronicReceiptDialog.confirmCountdownSeconds > 0">
            确认签收（{{ electronicReceiptDialog.confirmCountdownSeconds }}s）
          </template>
          <template v-else>确认签收</template>
        </el-button>
        <el-button :disabled="electronicReceiptDialog.submitting" @click="closeElectronicReceiptDialog">取消</el-button>
      </template>
    </ElectronicSignatureDialog>

    <DetailObsoleteApplication
      v-if="fileDetail" v-model="obsoleteDialog.visible" :file="fileDetail"
      :allowed="canSubmitObsoleteAction" @submitted="reloadAll"
    />
    <DetailLifecycleProjectionRepairDialog
      v-if="canInspectLifecycleProjection && fileDetail"
      v-model="lifecycleProjectionRepairVisible" :file-id="String(fileDetail.id)"
      :allowed="canInspectLifecycleProjection" :context-key="lifecycleProjectionRepairContextKey"
      :read-context-key="readLifecycleProjectionRepairContextKey"
      @repaired="handleLifecycleProjectionRepaired"
    />

    <el-dialog v-model="workflowDistributionVisible" class="dcc-detail-distribution-dialog" title="发送与签收记录" width="min(1100px, calc(100vw - 24px))" destroy-on-close>
      <WorkflowDistributionPanel
        v-if="fileDetail?.processInstanceId"
        :file-id="fileDetail.id" :process-instance-id="fileDetail.processInstanceId" :version-no="fileDetail.versionNo"
        :facts="{ status: fileDetail.status, effectiveMode: fileDetail.effectiveMode, effectiveDate: fileDetail.effectiveDate, effectiveTime: fileDetail.effectiveTime, controlledTime: fileDetail.controlledTime, activatedTime: fileDetail.activatedTime, distributedTime: fileDetail.distributedTime }"
        :receipts="distributionReceiptReader.state.rows"
        :receipts-loading="distributionReceiptReader.state.loading"
        :receipt-error="distributionReceiptReader.state.error"
        :automatic-result="distributionReceiptReader.state.automaticResult"
        :automatic-result-loading="distributionReceiptReader.state.loading"
        :automatic-result-error="distributionReceiptReader.state.automaticResultError"
        :can-retry-automatic="workflowDistributionVisible && canReadDistributionReceipts"
        :retry-automatic="retryCurrentAutomaticDistribution"
        @retried="handleAutomaticDistributionRetried"
        @refresh="distributionReceiptReader.load"
      />
    </el-dialog>

    <el-dialog v-model="publishDialog.visible" title="提交生效处理申请" width="520px" destroy-on-close>
      <el-alert
        v-if="publishDialog.inlineError"
        :closable="false"
        class="mb-16px"
        show-icon
        type="error"
        :title="publishDialog.inlineError"
      />
      <el-form label-width="96px">
        <el-form-item label="生效说明">
          <el-input
            v-model="publishDialog.reason"
            :autosize="{ minRows: 3, maxRows: 6 }"
            placeholder="请输入生效说明"
            type="textarea"
          />
        </el-form-item>
        <el-form-item
          v-for="task in publishDialog.startUserSelectTasks"
          :key="task.id"
          :label="`${task.name}审批人`"
        >
          <UserSelectV2
            v-model="publishDialog.startUserSelectAssignees[task.id]"
            multiple
            :placeholder="`请选择${task.name}审批人`"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="closePublishDialog">取消</el-button>
        <el-button type="primary" :loading="publishDialog.submitting" @click="submitPublishDialog">
          提交生效申请
        </el-button>
      </template>
    </el-dialog>

    <SupervisorReviewActions v-if="isDocControlReviewPage"
      :file-id="controlledFileId" :task-id="String(approvalTodoTask?.id || '')"
      :task-name="currentApprovalTaskName" :context-key="applicationRoundContextKey"
      :approve-text="approvalActionLabels.approveText"
      :blocked-reason="docControlReviewBlockedReason" :submitting="actionDialog.submitting || actionDialog.visible"
      @approve="openActionDialog('approve')" @reject="openActionDialog('reject')" />
    <SupervisorReviewActions v-if="isMatrixApprovalPage"
      :file-id="controlledFileId" :task-id="String(approvalTodoTask?.id || '')"
      :task-name="currentApprovalTaskName" :context-key="applicationRoundContextKey"
      approve-text="批准通过"
      :blocked-reason="matrixApprovalBlockedReason" :submitting="actionDialog.submitting || actionDialog.visible"
      @approve="openActionDialog('approve')" @reject="openActionDialog('reject')" />
    <SupervisorReviewActions v-if="isActualSignoffReviewPage"
      :file-id="controlledFileId" :task-id="String(approvalTodoTask?.id || '')"
      :task-name="currentApprovalTaskName" :context-key="applicationRoundContextKey"
      approve-text="审核通过"
      :blocked-reason="signoffReviewBlockedReason" :submitting="actionDialog.submitting || actionDialog.visible"
      @approve="openActionDialog('approve')" @reject="openActionDialog('reject')" />
    <SupervisorReviewActions v-if="isSupervisorReviewPage"
      :file-id="controlledFileId" :task-id="String(approvalTodoTask?.id || '')"
      :task-name="currentApprovalTaskName" :context-key="applicationRoundContextKey"
      :blocked-reason="supervisorReviewBlockedReason" :submitting="actionDialog.submitting"
      @approve="openActionDialog('approve')" @reject="openActionDialog('reject')" />
    <div v-if="canShowSignoffAssignment" class="h-120px" aria-hidden="true"></div>
    </div>
  </template>

  <el-dialog
    v-model="previewInfoDialogs.approval"
    title="审批矩阵批准情况"
    data-testid="dcc-controlled-preview-approval-dialog"
    width="900px"
    destroy-on-close
  >
    <el-table
      :data="previewApprovalRows"
      empty-text="当前文件暂无审批矩阵批准情况"
      max-height="520"
    >
      <el-table-column label="阶段" min-width="150" prop="stageDisplayName" />
      <el-table-column label="批准进度" align="center" width="110" prop="approvalProgressText" />
      <el-table-column label="批准状态" align="center" width="120">
        <template #default="{ row }">
          <el-tag :type="row.approvalStatusTagType">
            {{ row.approvalStatusLabel }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="审批方式" width="120" prop="approveMethodLabel" />
      <el-table-column label="通过比例" align="center" width="100" prop="approveRatioText" />
      <el-table-column label="解析审批人" min-width="260" prop="resolvedUserNames" show-overflow-tooltip />
      <el-table-column label="部门义务" min-width="280" prop="departmentObligationText" show-overflow-tooltip />
      <el-table-column label="负责人快照" min-width="360" prop="assigneeSnapshotText" show-overflow-tooltip />
      <el-table-column label="同层情况" min-width="140" prop="approvalHint" show-overflow-tooltip />
    </el-table>
  </el-dialog>

  <el-dialog
    v-model="previewInfoDialogs.distribution"
    title="分发信息"
    data-testid="dcc-controlled-preview-distribution-dialog"
    width="1040px"
    destroy-on-close
  >
    <el-table
      :data="distributionStatusRows"
      empty-text="当前版本暂无分发记录"
      max-height="520"
    >
      <el-table-column label="部门" min-width="180">
        <template #default="{ row }">
          {{ deptNameMap.get(row.departmentId) || '部门名称未记录' }}
        </template>
      </el-table-column>
      <el-table-column label="发放方式" width="130">
        <template #default="{ row }">
          {{ getDistributionMediumLabel(row.distributionMedium) }}
        </template>
      </el-table-column>
      <el-table-column label="状态" align="center" width="120">
        <template #default="{ row }">
          <el-tag :type="getDistributionStatusTagType(row.status)">
            {{ getDistributionStatusLabel(row.status, fileDetail) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="接收人" min-width="260" show-overflow-tooltip>
        <template #default="{ row }">
          {{ getDistributionRecipientDisplay(row) }}
        </template>
      </el-table-column>
      <el-table-column label="发放人" min-width="160">
        <template #default="{ row }">
          {{ getDistributionAckUserSummary(row, userNameMap) }}
        </template>
      </el-table-column>
      <el-table-column label="发放日期" align="center" width="170">
        <template #default="{ row }">
          {{ formatControlledFileDateTime(row.acknowledgedAt) }}
        </template>
      </el-table-column>
      <el-table-column label="回收人" min-width="160">
        <template #default="{ row }">
          {{ getDistributionRecoverUserSummary(row) }}
        </template>
      </el-table-column>
      <el-table-column label="回收日期" align="center" width="170">
        <template #default="{ row }">
          {{ formatControlledFileDateTime(row.recoveredAt) }}
        </template>
      </el-table-column>
    </el-table>
  </el-dialog>

  <el-dialog
    v-model="previewInfoDialogs.version"
    title="版本历史"
    data-testid="dcc-controlled-preview-version-dialog"
    width="980px"
    destroy-on-close
  >
    <el-table
      :data="versionHistoryRows"
      empty-text="当前文件暂无版本历史"
      max-height="520"
    >
      <el-table-column label="标题" min-width="220" prop="title" show-overflow-tooltip />
      <el-table-column label="文件编号" min-width="150" prop="fileNumber" show-overflow-tooltip />
      <el-table-column label="版本" align="center" width="100" prop="versionNo"><template #default="{ row }">{{ getDccVersionDisplayText(row.versionNo) }}</template></el-table-column>
      <el-table-column label="升版原因/变更说明" min-width="220" show-overflow-tooltip>
        <template #default="{ row }">
          <span data-testid="dcc-detail-version-history-change-reason">
            {{ getVersionChangeReasonText(row) }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="状态" align="center" width="120">
        <template #default="{ row }">
          <el-tag :type="getDetailStatusTagType(row.status)">
            {{ getDetailStatusLabel(row.status) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="生效日期" align="center" width="130">
        <template #default="{ row }">
          {{ formatControlledFileDate(row.effectiveDate) }}
        </template>
      </el-table-column>
      <el-table-column label="发布时间" align="center" width="170">
        <template #default="{ row }">
          {{ formatControlledFileDateTime(row.publishedTime) }}
        </template>
      </el-table-column>
      <el-table-column label="作废时间" align="center" width="170">
        <template #default="{ row }">
          {{ formatControlledFileDateTime(row.obsoletedTime) }}
        </template>
      </el-table-column>
      <el-table-column label="后继版本" min-width="220" show-overflow-tooltip>
        <template #default="{ row }">
          <span data-testid="dcc-detail-version-successor-summary">
            {{ getSuccessorVersionSummary(row) }}
          </span>
        </template>
      </el-table-column>
    </el-table>
  </el-dialog>

  <el-dialog
    v-model="controlledPrintDialog.visible"
    title="受控打印"
    data-testid="dcc-controlled-print-dialog"
    width="560px"
    destroy-on-close
  >
    <el-alert
      v-if="controlledPrintDialog.inlineError"
      type="error"
      :title="controlledPrintDialog.inlineError"
      show-icon
      :closable="false"
      class="mb-12px"
    />
    <el-form label-width="96px" :model="controlledPrintDialog.form">
      <el-form-item label="打印用途" :error="controlledPrintDialog.fieldErrors.purpose">
        <el-input
          v-model="controlledPrintDialog.form.purpose"
          type="textarea"
          :rows="3"
          maxlength="255"
          show-word-limit
          placeholder="请输入本次受控打印用途"
        />
      </el-form-item>
      <el-form-item label="份数" :error="controlledPrintDialog.fieldErrors.copies">
        <el-input-number
          v-model="controlledPrintDialog.form.copies"
          :min="1"
          :max="999"
          :precision="0"
          controls-position="right"
          class="w-100%"
        />
      </el-form-item>
      <el-form-item label="接收部门" :error="controlledPrintDialog.fieldErrors.receivingDepartment">
        <div class="w-full" data-testid="dcc-controlled-print-receiving-department-select">
          <el-select
            v-model="controlledPrintDialog.form.receivingDepartment"
            class="w-100%"
            filterable
            allow-create
            default-first-option
            clearable
            placeholder="请选择或输入接收部门"
          >
            <el-option
              v-for="department in controlledPrintReceivingDepartmentOptions"
              :key="department"
              :label="department"
              :value="department"
            />
          </el-select>
        </div>
      </el-form-item>
      <el-form-item label="使用位置" :error="controlledPrintDialog.fieldErrors.useLocation">
        <div class="w-full" data-testid="dcc-controlled-print-use-location-select">
          <el-select
            v-model="controlledPrintDialog.form.useLocation"
            class="w-100%"
            filterable
            allow-create
            default-first-option
            clearable
            placeholder="请选择或输入使用位置"
          >
            <el-option
              v-for="location in controlledPrintUseLocationOptions"
              :key="location"
              :label="location"
              :value="location"
            />
          </el-select>
        </div>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="closeControlledPrintDialog">取消</el-button>
      <el-button
        type="primary"
        :loading="controlledPrintDialog.submitting"
        @click="submitControlledPrint"
      >
        生成受控打印件
      </el-button>
    </template>
  </el-dialog>

  <el-dialog
    v-model="controlledPrintResultDialog.visible"
    title="受控打印已生成"
    data-testid="dcc-controlled-print-result-dialog"
    width="640px"
  >
    <el-alert
      class="mb-12px"
      type="success"
      title="本次受控打印已形成可追溯记录"
      description="以下信息来自本次打印记录，可用于现场核对、审计抽查和后续回收盘点。"
      show-icon
      :closable="false"
    />
    <el-descriptions v-if="controlledPrintResultDialog.record" :column="2" border>
      <el-descriptions-item label="打印编号">
        {{ controlledPrintResultDialog.record.printNo }}
      </el-descriptions-item>
      <el-descriptions-item label="份数">
        {{ controlledPrintResultDialog.record.copies }}
      </el-descriptions-item>
      <el-descriptions-item label="打印人">
        {{
          controlledPrintResultDialog.record.printUserName ||
          userNameMap.get(controlledPrintResultDialog.record.printUserId) ||
          '用户姓名未记录'
        }}
      </el-descriptions-item>
      <el-descriptions-item label="打印时间">
        {{ formatControlledFileDateTime(controlledPrintResultDialog.record.printTime) }}
      </el-descriptions-item>
      <el-descriptions-item label="审批策略" :span="2">
        直接受控打印（当前文件类别无需打印审批，状态 DIRECT_PRINTED）
      </el-descriptions-item>
      <el-descriptions-item label="副本编号" :span="2">
        <span data-testid="dcc-controlled-print-result-copy-nos">
          {{ formatControlledPrintCopyNumberList(controlledPrintResultDialog.record) }}
        </span>
      </el-descriptions-item>
    </el-descriptions>
    <template #footer>
      <el-button @click="controlledPrintResultDialog.visible = false">关闭</el-button>
      <el-button type="primary" @click="handleViewLatestControlledPrintRecord">
        查看打印记录
      </el-button>
    </template>
  </el-dialog>

  <ControlledFileMetadataDialog
    v-model="metadataDialogVisible"
    :file="fileDetail"
    :categories="categories"
    :directories="directories"
    @saved="handleMetadataSaved"
  />

  <el-dialog
    v-model="attachmentPreviewDialogVisible"
    :title="selectedAttachmentPreview?.fileName || '附件预览'"
    width="88vw"
    top="5vh"
    destroy-on-close
  >
    <ProtectedPdfViewer
      v-if="selectedAttachmentPreviewSource"
      :preview-source="selectedAttachmentPreviewSource"
      :title="selectedAttachmentPreview?.fileName || '附件预览'"
    />
  </el-dialog>
</template>

<script lang="ts" setup>
import ControlledFileSignatureTime from '../shared/ControlledFileSignatureTime.vue'
import SignatureTimeLink from '@/views/signature-governance/components/SignatureTimeLink.vue'
import { signatureRecordSignedAt } from '@/views/signature-governance/components/signatureRecordEvidence'
import { readBusinessEvidence } from '@/views/mes/pro/processpool/components/businessEvidenceDisplay'
import ElectronicSignatureDialog from '@/components/SignatureCredentialInput/ElectronicSignatureDialog.vue'
import { createSignature, type SignatureFields } from '@/components/SignatureCredentialInput/signatureTime'
import { type ListColumnFilterDefinition } from '@/hooks/web/useListColumnFilter'

import ControlledFileBrowseRecords from './ControlledFileBrowseRecords.vue'
import { getControlledDetailPersonText } from './controlled-detail-people'
import ControlledDetailApprovalPanel from './ControlledDetailApprovalPanel.vue'
import ControlledDetailVersionPanel from './ControlledDetailVersionPanel.vue'
import ControlledDetailDistributionPanel from './ControlledDetailDistributionPanel.vue'
import { canReadControlledDistributionReceipts } from './controlled-detail-distribution'
import { assertRelationApplicationSelection, type DetailRelationApplicationSelection } from './relation-contract'
import { getDccVersionDisplayText } from '../shared/version-display'
import ControlledFileAttachments from './ControlledFileAttachments.vue'
import ReviewDocumentPreview from './ReviewDocumentPreview.vue'
import type { UploadProps, UploadUserFile } from 'element-plus'
import DetailApplicationHistory from './DetailApplicationHistory.vue'
import SupervisorReviewActions from './SupervisorReviewActions.vue'
import ReviewSectionNavigation from './ReviewSectionNavigation.vue'
import { resolveApplicationRoundSelection, validateApplicationApprovalRead, validateApplicationRoundMappings, requireDelayedConfirmationRound, type ApplicationApprovalRead } from './application-round-context'
import { getControlledFileApplicationRounds, getControlledFileApplicationProgress } from '@/api/dcc/controlledFile/applicationRead'
import { resolveApprovalProgressScope, buildNativeApprovalProgress, getNativeApprovalFlowUnavailableReason, resolveSignatureDuty, resolveRecordedSignatureDuty, type ApprovalProgressScope, type ApprovalProgressStage } from './native-approval-progress'
import DetailRelationsPanel from './DetailRelationsPanel.vue'
import DetailApplicationPanel from './DetailApplicationPanel.vue'
import DetailLifecycleProjectionRepairDialog from './DetailLifecycleProjectionRepairDialog.vue'
import { getTenantId, getVisitTenantId } from '@/utils/auth'
import DetailSignoffAssignment from './DetailSignoffAssignment.vue'
import DelayedEffectiveConfirmationPanel from '../workflow/DelayedEffectiveConfirmationPanel.vue'
import { effectiveFacts, formatDelayedEffectiveFact } from '../workflow/effective-facts'
import { getDelayedEffectiveConfirmation, confirmDelayedEffectiveness, type DelayedEffectiveConfirmationContext,
  type DelayedEffectiveConfirmationCommand } from '@/api/dcc/controlledFile/applicationRead'
import DetailObsoleteApplication from './DetailObsoleteApplication.vue'
import { revisionChangeLabel, pendingRevisionApplications, requireRevisionReworkSource, type RevisionIntent } from '../revision/revision-model'
import WorkflowDistributionPanel from '../workflow/WorkflowDistributionPanel.vue'
import DistributionReadPanel from './DistributionReadPanel.vue'
import { getDistributionRecipientReceipts, getAutomaticDistributionResult, retryAutomaticDistribution,
  type AutomaticDistributionRetryRequest } from '@/api/dcc/controlledFile/distribution'
import { createDistributionReceiptReader } from './distribution-receipt-reader'
import { trainingUploadSession } from '../workflow/workflow-actions'
import { buildWorkingBrowserRoute } from '../shared/working-browser-navigation'
import { buildSubmittedApplicationRoute, requireSubmittedApplicationId } from '../shared/submitted-application-navigation'
import * as DefinitionApi from '@/api/bpm/definition'
import * as ProcessInstanceApi from '@/api/bpm/processInstance'
import * as TaskApi from '@/api/bpm/task'
import { CandidateStrategy, NodeId } from '@/components/SimpleProcessDesignerV2/src/consts'
import { getFileCategoryList, type ControlledFileCategoryVO } from '@/api/dcc/controlledFile/fileCategories'
import { getDirectoryTree, type ControlledFileDirectoryVO } from '@/api/dcc/controlledFile/directories'
import {
  prepareControlledFileApplicationRestart,
  acknowledgeElectronicDistribution,
  createDistributionRecipientSignTask,
  getDistributionAssignableUsers,
  acknowledgePaperDistribution,
  acknowledgeControlledFileTraining,
  approveExternalFileReviewTask,
  cleanupControlledFileUploadSession,
  cleanupControlledFileUploadTicket,
  createControlledFilePrintRecord,
  createControlledFileUploadSessionId,
  createExternalFileReviewSignTask,
  deleteWithdrawnControlledFile,
  getControlledFile,
  getControlledFileAccessExplanation,
  getControlledFilePrintHtml,
  getControlledFilePrintRecords,
  getControlledFileTaskActionReadiness,
  getControlledFileUploadDirectoryTree,
  getPaperDistributionRecords,
  isControlledFileTaskPasswordInvalidError,
  publishControlledFile,
  recoverPaperDistribution,
  recognizeControlledFileProjectCode,
  resubmitWithdrawnControlledFile,
  rejectExternalFileReviewTask,
  retryControlledFileStamp,
  returnExternalFileReviewTask,
  transferExternalFileReviewTask,
  triggerControlledFileDownload,
  downloadCheckedOutFileWithName,
  confirmControlledFileDownload,
  uploadControlledFileTrainingRecord,
  uploadControlledFilePreview,
  withdrawControlledFile,
  withdrawObsoleteApplication,
  type ControlledFileDistributionRecipientStatusVO,
  type ControlledFileDistributionStatusVO,
  type ControlledFileDistributionMedium,
  type ControlledFileDistributionScopeVO,
  type ControlledFilePaperDistributionRecordVO,
  type ControlledFilePrintCreateReqVO,
  type ControlledFilePrintRecordVO,
  type ControlledFileAccessExplanationVO,
  type ControlledFileRouteSnapshotVO,
  type ControlledFileUploadDirectoryNodeVO,
  type ControlledFileUploadRespVO,
  type ControlledFileSignatureSummaryVO,
  type ControlledFileTaskReadinessBlockerVO,
  type ControlledFileVersionHistoryVO,
  type ControlledFileAttachmentVO,
  type ControlledFileVO
} from '@/api/dcc/controlledFile/workflow'
import { getSimpleDeptList, type DeptVO } from '@/api/system/dept'
import { getSimpleUserList, type UserVO } from '@/api/system/user'
import { useUserStore } from '@/store/modules/user'
import { useApprovalTodoBadgeStoreWithOut } from '@/store/modules/approvalTodoBadge'
import UserSelectV2 from '@/views/system/user/components/UserSelectV2.vue'
import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import PublicationFollowupPanel from './PublicationFollowupPanel.vue'
import { useUserTableColumns, type UserTableColumnDefinition } from '@/hooks/web/useUserTableColumns'
import type { TableQuickFilterDefinition } from '@/hooks/web/useTableQuickFilter'
import { checkPermi } from '@/utils/permission'
import { downloadByData } from '@/utils/filt'
import { generateUUID } from '@/utils'
import {
  findActiveBusinessAction,
  type FormInstanceVO
} from '@/api/form-center/instance'
import { resolveBusinessAction, type BusinessActionContextVO } from '@/api/form-center/businessAction'
import { resolveControlledActionProjection } from '@/api/form-center/actionProjection'
import {
  getDccElectronicSignaturePage,
  type DccElectronicSignatureVO
} from '@/api/dcc/controlledFile/signatures'
import {
  exportControlledFileApprovalWord,
  getActiveApprovalPrintTemplate,
  getControlledFileApprovalPrintHtml,
  type ApprovalPrintTemplateVO
} from '@/api/dcc/controlledFile/approvalPrintTemplate'
import {
  DCC_APPROVAL_WRONG_PASSWORD_MESSAGE,
  getDccApprovalActionLabels,
  resolveDccApprovalSignatureErrorMessage,
  submitDccApprovalAction,
  validateDccApprovalActionForm,
  type DccApprovalActionMode
} from './approval-actions'
import {
  DCC_BPM_TASK_STATUS,
  buildDccTaskStageProgress,
  type DccTaskLike,
  type DccTaskStageProgress
} from '../shared/approval'
import {
  getDccControlledFileStatusLabel,
  hasDccControlledFileActionProjection,
  isDccControlledFileActionAllowed,
  isDccControlledFileWithdrawableStatus,
  type DccControlledFileStatus
} from '../shared/lifecycle'
import { getControlledFileHandlingSummary } from '../shared/handlingSummary'
import { resolveDccStageDisplayName } from '../shared/stage-name'
import { ROUTE_APPROVE_METHOD_OPTIONS, ROUTE_CANDIDATE_SOURCE_OPTIONS, getOptionLabel } from '../shared/options'
import { flattenTree } from '../shared/utils'
import ControlledFileBasicInfoPanel from '../shared/ControlledFileBasicInfoPanel.vue'
import ControlledFileMetadataDialog from '../shared/ControlledFileMetadataDialog.vue'
import ProtectedPdfViewer from '../view/index.vue'
import { buildDccControlledFileAttachmentPreviewSource, buildDccControlledFilePreviewSource } from '@/api/common/filePreview'
import { normalizeDccBodyReadContext, readDccBodyReadContextRoute, serializeDccBodyReadContext, type DccBodyReadContext } from '@/api/dcc/controlledFile/bodyReadContext'
import { resolveDetailReadSelection } from './detail-read-context'
import { resolveDccApprovalBodyReadContext } from '@/views/bpm/processInstance/detail/dcc-business-identity'
import { getDccSignatureOpinionLabel } from '../shared/signature-evidence'
import { buildControlledFileViewerPath, isControlledFileViewerMode, resolveControlledFileTraceabilityScope } from '../view/presentation';
import {
  flattenTrainingAssignments,
  formatControlledFileDate,
  formatControlledFileDateTime,
  buildDetailLifecycleTimelineItems,
  buildDetailUserDisplayName,
  getDetailActionState,
  getDistributionMediumLabel,
  getDistributionAckUserSummary,
  getDetailStatusLabel,
  getDetailStatusTagType,
  getDistributionRecipientSummary,
  getDistributionStatusLabel,
  getDetailTrainingCompletionSummary,
  getDetailTrainingAssignmentSummary,
  getPendingTrainingAssignments,
  getControlledCopyHashStatusLabel,
  getControlledCopyHashStatusTagType,
  getSignatureActionLabel,
  getSignatureActorSummary,
  getSignatureEvidenceStatusLabel,
  getSignatureEvidenceStatusTagType,
  getSignatureMeaningLabel,
  formatSignatureSnapshotValue,
  getTrainingAssignmentUserSummary,
  formatSignatureHashShort,
  isVersionHistoryVisibleToReader,
  resolveReadSideErrorMessage
} from './presentation'

const actionFields = createSignature()
const taskFields = createSignature()
const receiptFields = createSignature()

defineOptions({ name: 'DccControlledFileDetail' })

const route = useRoute()
const router = useRouter()
const message = useMessage()
const userStore = useUserStore()
const currentUserId = computed(() => userStore.getUser.id)
const toExactUserId = (value: unknown) => {
  if ((typeof value !== 'string' && typeof value !== 'number')
    || typeof value === 'number' && !Number.isSafeInteger(value)) return undefined
  const id = String(value)
  return /^[1-9][0-9]*$/.test(id) && BigInt(id) <= 9223372036854775807n ? id : undefined
}
const detailReadSelectionState = computed(() => {
  try { return { selection: resolveDetailReadSelection(String(route.params.id || ''), route.query), error: '' } }
  catch (error) { return { selection: undefined, error: error instanceof Error ? error.message : String(error) } }
})

const DOC_CONTROL_ROLE_CODE = 'doc_control'
const APPLICANT_REWORK_TASK_DEFINITION_KEY = 'APPLICANT_REWORK'

const DCC_PUBLISH_ACTION_CODE = 'PUBLISH'
const hasMetadataEditorRole = (roles: string[]) => roles.includes(DOC_CONTROL_ROLE_CODE) || checkPermi(['dcc:controlled-file:edit'])

const fileDetail = ref<ControlledFileVO>()
const pendingRevisions = computed(() => fileDetail.value
  ? pendingRevisionApplications(fileDetail.value.id, fileDetail.value.versionHistory || []) : [])
const viewerIdentityError = computed(() => fileDetail.value
  && (typeof fileDetail.value.fileName !== 'string' || !fileDetail.value.fileName.trim())
  ? '所选文件完整名称未返回，请重新读取对应版本' : detailBodyPreviewState.value.error)
const attachmentPreviewDialogVisible = ref(false)
const selectedAttachmentPreview = ref<ControlledFileAttachmentVO>()
const fileAccessExplanation = ref<ControlledFileAccessExplanationVO | null>(null)
const accessExplanationError = ref('')
const activeObsoleteAction = ref<FormInstanceVO | null>(null)
const activeObsoleteActionError = ref('')
const activePublishAction = ref<FormInstanceVO | null>(null)
const activePublishActionError = ref('')
const categories = ref<ControlledFileCategoryVO[]>([])
const directories = ref<ControlledFileDirectoryVO[]>([])
const activeApprovalPrintTemplate = ref<ApprovalPrintTemplateVO | null>(null)
const withdrawLoading = ref(false)
const obsoleteCancelLoading = ref(false)
const publishCancelLoading = ref(false)
const deleteWithdrawnLoading = ref(false)
const resubmitWithdrawnLoading = ref(false)
const retryStampLoading = ref(false)
const processPrintLoading = ref(false)
const processExportLoading = ref(false)
const controlledPrintRecordsLoading = ref(false)
const controlledPrintRecordsError = ref('')
const controlledPrintRecords = ref<ControlledFilePrintRecordVO[]>([])
const controlledPrintRecordsTableRef = ref()
const controlledPrintAutoOpenKey = ref('')
const latestControlledPrintRecordId = ref<number>()
const controlledPrintHighlightRecordId = ref<number>()
let controlledPrintHighlightTimer: ReturnType<typeof setTimeout> | undefined
const projectCodeRecognitionLoading = ref(false)
const trainingAckLoading = ref(false)
const paperDistributionAckLoadingId = ref<number>()
const paperDistributionRecoverLoadingId = ref<number>()
const electronicReceiptLoadingRecipientId = ref<number>()
const receiptAssignmentDialog = reactive({ visible: false, loadingOptions: false, submitting: false,
  inlineError: '', distributionId: undefined as number | undefined, recipientId: undefined as number | undefined,
  options: [] as Array<{ id: number; name: string; departmentName: string }>, userIds: [] as number[] })
const metadataDialogVisible = ref(false)
const previewInfoDialogs = reactive({
  approval: false,
  distribution: false,
  version: false
})
const approvalLoading = ref(false)
const categoryNameMap = ref(new Map<number, string>())
const directoryNameMap = ref(new Map<number, string>())
const directoryPathMap = ref(new Map<number, string>())
const userNameMap = ref(new Map<number, string>())
const approvalUserNameMap = ref(new Map<number, string>())
const deptNameMap = ref(new Map<number, string>())
const departmentList = ref<DeptVO[]>([])
const approvalTodoTask = ref<any>()
const signoffAssignmentRef = ref<InstanceType<typeof DetailSignoffAssignment>>()
const signoffAssignmentState = ref<{ fileId: string; taskId: string; assigned: boolean | undefined }>()
const isSignoffTask = computed(() => !isExternalReviewProcess.value && approvalTodoTask.value?.taskDefinitionKey === 'MATRIX_REVIEW')
const approvalProcessInstanceId = computed(() => detailReadSelectionState.value.error ? ''
  : detailReadSelectionState.value.selection?.bpmRound || fileDetail.value?.processInstanceId || '')
const applicationApprovalRead = ref<ApplicationApprovalRead>()
const applicationRoundContextKey = computed(() => JSON.stringify([String(fileDetail.value?.id || ''), route.fullPath, String(currentUserId.value)]))
const applicationRoundSelection = computed(() => resolveApplicationRoundSelection({
  fileId: fileDetail.value?.id,
  requestedFileId: controlledFileId.value,
  nativeBpmRound: fileDetail.value?.processInstanceId,
  requestedBpmRound: detailReadSelectionState.value.selection?.bpmRound,
  requestedTaskId: detailReadSelectionState.value.selection?.taskId,
  contextKey: applicationRoundContextKey.value,
  readContext: applicationApprovalRead.value
}))
const signoffReadyForReview = computed(() => signoffAssignmentState.value?.assigned === true
  && signoffAssignmentState.value.taskId === String(approvalTodoTask.value?.id || '')
  && signoffAssignmentState.value.fileId === String(fileDetail.value?.id || ''))
const currentApprovalTaskName = computed(() => {
  const task = approvalTodoTask.value
  if (task?.taskDefinitionKey === 'MATRIX_APPROVAL') return '会签批准'
  if (isSignoffTask.value && currentApprovalApplicationType.value) {
    const state = signoffAssignmentState.value
    if (state?.fileId !== String(fileDetail.value?.id || '') || state.taskId !== String(task?.id || '')
      || typeof state.assigned !== 'boolean')
      return '会签阶段（正在核验指派状态）'
    return state.assigned ? '实际会签人会签' : '部门负责人签名指派'
  }
  return resolveDccStageDisplayName(task?.taskDefinitionKey, task?.name)
})
const approvalTaskList = ref<DccTaskLike[]>([])
const stageProgressList = ref<ApprovalProgressStage[]>([])
const approvalProgressScope = ref<ApprovalProgressScope>()
const isDelayedEffectiveTask=computed(()=>!viewerMode.value && !isBrowserTraceabilityPage.value && fileDetail.value?.effectiveMode==='DELAYED'
  && fileDetail.value?.status==='PENDING_DELAYED_EFFECTIVE_CONFIRM' && approvalTodoTask.value?.taskDefinitionKey==='DELAYED_EFFECTIVE_CONFIRM'
  && String(fileDetail.value.requesterId)===String(currentUserId.value)
  && approvalTodoTask.value.processInstanceId===approvalProcessInstanceId.value)
const delayedConfirmationContext=ref<DelayedEffectiveConfirmationContext>(),delayedConfirmationError=ref('')
let delayedConfirmationSequence=0
const delayedConfirmationIdentity=computed(()=>JSON.stringify([route.fullPath,String(fileDetail.value?.id),String(currentUserId.value),
  approvalTodoTask.value?.id,approvalProcessInstanceId.value,approvalProgressScope.value?.flowContract,
  applicationRoundSelection.value.primaryBpmRound,applicationRoundSelection.value.blockedReason,isDelayedEffectiveTask.value,
  fileDetail.value?.status,fileDetail.value?.effectiveMode]))
const loadDelayedConfirmation=async()=>{
  const token=++delayedConfirmationSequence,identity=delayedConfirmationIdentity.value;delayedConfirmationContext.value=undefined;delayedConfirmationError.value=''
  if(!isDelayedEffectiveTask.value)return
  const scope=approvalProgressScope.value,task=approvalTodoTask.value,file=fileDetail.value
  if(!scope || !task || !file){delayedConfirmationError.value='本次确认的正式属性轮次尚未读取';return}
  try {
    const attributeRound=requireDelayedConfirmationRound({fileId:String(file.id),bpmRound:approvalProcessInstanceId.value,
      primaryBpmRound:applicationRoundSelection.value.primaryBpmRound,blockedReason:applicationRoundSelection.value.blockedReason,flowContract:scope.flowContract})
    const context=await getDelayedEffectiveConfirmation(file.id,String(task.id),approvalProcessInstanceId.value,attributeRound)
    if(token===delayedConfirmationSequence && identity===delayedConfirmationIdentity.value && isDelayedEffectiveTask.value)delayedConfirmationContext.value=context
  }catch(error){if(token===delayedConfirmationSequence && identity===delayedConfirmationIdentity.value)delayedConfirmationError.value=error instanceof Error?error.message:String(error)}
}
const saveDelayedConfirmation=async(command:DelayedEffectiveConfirmationCommand, fields: SignatureFields)=>{
  if(!isDelayedEffectiveTask.value || !delayedConfirmationContext.value)throw new Error('本轮延迟生效确认任务已变化，请重新读取')
  return await confirmDelayedEffectiveness(delayedConfirmationContext.value,command,fields)
}
onBeforeUnmount(()=>{delayedConfirmationSequence++})
const approvalProgressError = ref('')
const approvalProgressNotice = ref('')
const paperDistributionRecords = ref<ControlledFilePaperDistributionRecordVO[]>([])
const dccSignatureEvidenceLoading = ref(false)
const dccSignatureEvidenceList = ref<DccElectronicSignatureVO[]>([])
const dccSignatureEvidenceTotal = ref(0)
const dccSignatureEvidenceError = ref('')
let dccSignatureEvidenceRequestSequence = 0
const dccSignatureEvidenceQueryParams = reactive({
  pageNo: 1,
  pageSize: 10
})
const stampedPdfUploadRef = ref()
const applicantTrainingRecordUploadRef = ref()
const externalOutputUploadRef = ref()
const stampedPdfFileList = ref<UploadUserFile[]>([])
const applicantTrainingRecordFileList = ref<UploadUserFile[]>([])
const externalOutputFileList = ref<UploadUserFile[]>([])
const fourthNodeUploadSessionId = ref(createControlledFileUploadSessionId())
const applicantTrainingRecordUploadSessionId = ref(createControlledFileUploadSessionId())
const externalOutputUploadSessionId = ref(createControlledFileUploadSessionId())
let applicantTrainingRecordUploadSequence = 0
const docControlDirectoryTreeOptions = ref<ControlledFileUploadDirectoryNodeVO[]>([])
const docControlDirectoryTreeLoading = ref(false)

type DccTaskActionMode = 'return' | 'transfer' | 'sign'

const dccSignatureEvidenceDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'versionNo', label: '版本', width: 110 },
  { key: 'signer', label: '签名人', minWidth: 220 },
  { key: 'departmentPost', label: '部门/岗位', minWidth: 190 },
  { key: 'role', label: '角色', minWidth: 150 },
  { key: 'action', label: '动作', width: 120 },
  { key: 'meaning', label: '签名含义', width: 140 },
  { key: 'purpose', label: '签名目的', minWidth: 150 },
  { key: 'authorizationBasis', label: '权限依据', minWidth: 240 },
  { key: 'signatureMode', label: '签名方式', width: 120 },
  { key: 'sourceFileHash', label: '源文件 hash', width: 150 },
  { key: 'controlledCopy', label: '受控副本', width: 130 },
  { key: 'controlledCopyHash', label: '副本 hash', width: 150 },
  { key: 'evidenceStatus', label: '证据状态', width: 120 },
  { key: 'evidenceHash', label: '证据 hash', width: 150 },
  { key: 'comment', label: '签名意见', minWidth: 240 },
  { key: 'signedAt', label: '实际完成时间', width: 180 }
]
const {
  isColumnVisible: isDccSignatureEvidenceColumnVisible,
  getColumnWidthString: getDccSignatureEvidenceColumnWidthString,
  getColumnMinWidthString: getDccSignatureEvidenceColumnMinWidthString,
  handleHeaderDragend: handleDccSignatureEvidenceHeaderDragend
} = useUserTableColumns('dcc.controlledFile.detail.signatureEvidence', dccSignatureEvidenceDefaultColumns)

const detailListQueryModel = reactive({})
const detailListFilterDefinitions: TableQuickFilterDefinition[] = []
const detailListQuickFilterState = reactive({})
const detailListOperatorOptions = []
const createDetailListState = () => reactive({ pageNo: 1, pageSize: 10 })
const routeSnapshotListState = createDetailListState()
const versionHistoryListState = createDetailListState()
const distributionStatusListState = createDetailListState()
const controlledPrintRecordListState = createDetailListState()
const trainingStatusListState = createDetailListState()
const signatureTraceListState = createDetailListState()
function getPagedDetailRows<T>(rows: T[], pageNo: number, pageSize: number) {
  if (!rows.length) {
    return []
  }
  const safePageSize = Math.max(1, Number(pageSize) || 10)
  const safePageNo = Math.min(
    Math.max(1, Number(pageNo) || 1),
    Math.max(1, Math.ceil(rows.length / safePageSize))
  )
  const startIndex = (safePageNo - 1) * safePageSize
  return rows.slice(startIndex, startIndex + safePageSize)
}

const routeSnapshotDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'stageDisplayName', label: '阶段', minWidth: 240 },
  { key: 'candidateText', label: '候选摘要', minWidth: 260 },
  { key: 'approvalRequirementText', label: '审批要求', minWidth: 260 },
  { key: 'resolvedUserNames', label: '解析审批人', minWidth: 260 },
  { key: 'departmentObligationText', label: '部门义务', minWidth: 300 },
  { key: 'assigneeSnapshotText', label: '负责人快照', minWidth: 360 }
]
const {
  columns: routeSnapshotColumns,
  saving: routeSnapshotColumnSaving,
  isColumnVisible: isRouteSnapshotColumnVisible,
  getColumnWidthString: getRouteSnapshotColumnWidthString,
  getColumnMinWidthString: getRouteSnapshotColumnMinWidthString,
  handleHeaderDragend: handleRouteSnapshotHeaderDragend,
  saveConfig: saveRouteSnapshotColumnConfig
} = useUserTableColumns('dcc.controlledFile.detail.routeSnapshot', routeSnapshotDefaultColumns)

const versionHistoryDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'title', label: '标题', minWidth: 220 },
  { key: 'fileNumber', label: '文件编号', minWidth: 150 },
  { key: 'versionNo', label: '版本', width: 100 },
  { key: 'changeReasonText', label: '升版原因/变更说明', minWidth: 220 },
  { key: 'distributionMedium', label: '发放方式', minWidth: 140 },
  { key: 'sourceTraceText', label: '版本来源', minWidth: 220 },
  { key: 'operatorText', label: '操作人/时间', minWidth: 210 },
  { key: 'hashText', label: '内容哈希', minWidth: 220 },
  { key: 'approvalResultText', label: '审批/发布结果', minWidth: 220 },
  { key: 'status', label: '状态', width: 120 },
  { key: 'publishedTime', label: '发布时间', width: 180 },
  { key: 'obsoletedTime', label: '作废时间', width: 180 },
  { key: 'successorVersionSummary', label: '后继版本', minWidth: 220 },
  { key: 'operation', label: '操作', width: 120, hideable: false, business: false, sortable: false }
]
const {
  columns: versionHistoryColumns,
  saving: versionHistoryColumnSaving,
  isColumnVisible: isVersionHistoryColumnVisible,
  getColumnWidthString: getVersionHistoryColumnWidthString,
  getColumnMinWidthString: getVersionHistoryColumnMinWidthString,
  handleHeaderDragend: handleVersionHistoryHeaderDragend,
  saveConfig: saveVersionHistoryColumnConfig
} = useUserTableColumns('dcc.controlledFile.detail.versionHistory', versionHistoryDefaultColumns)

const distributionStatusDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'departmentName', label: '部门', minWidth: 180 },
  { key: 'recipientText', label: '接收人', minWidth: 280 },
  { key: 'distributionSummaryText', label: '分发摘要', minWidth: 300 },
  { key: 'recoverySummaryText', label: '回收摘要', minWidth: 260 },
  { key: 'operation', label: '操作', width: 300, hideable: false, business: false, sortable: false }
]
const {
  columns: distributionStatusColumns,
  saving: distributionStatusColumnSaving,
  isColumnVisible: isDistributionStatusColumnVisible,
  getColumnWidthString: getDistributionStatusColumnWidthString,
  getColumnMinWidthString: getDistributionStatusColumnMinWidthString,
  handleHeaderDragend: handleDistributionStatusHeaderDragend,
  saveConfig: saveDistributionStatusColumnConfig
} = useUserTableColumns('dcc.controlledFile.detail.distributionStatus', distributionStatusDefaultColumns)

const controlledPrintRecordDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'printNo', label: '打印编号', minWidth: 210 },
  { key: 'fileNumber', label: '文件编号', minWidth: 160 },
  { key: 'versionNo', label: '版本', width: 100 },
  { key: 'copies', label: '份数', width: 90 },
  { key: 'copyNumbers', label: '副本编号', minWidth: 220 },
  { key: 'purpose', label: '打印用途', minWidth: 180 },
  { key: 'receivingDepartment', label: '接收部门', minWidth: 140 },
  { key: 'useLocation', label: '使用位置', minWidth: 140 },
  { key: 'printUserName', label: '打印人', minWidth: 180 },
  { key: 'printTime', label: '打印时间', width: 180 },
  { key: 'approvalStatus', label: '审批/打印状态', width: 150 }
]
const {
  columns: controlledPrintRecordColumns,
  saving: controlledPrintRecordColumnSaving,
  isColumnVisible: isControlledPrintRecordColumnVisible,
  getColumnWidthString: getControlledPrintRecordColumnWidthString,
  getColumnMinWidthString: getControlledPrintRecordColumnMinWidthString,
  handleHeaderDragend: handleControlledPrintRecordHeaderDragend,
  saveConfig: saveControlledPrintRecordColumnConfig
} = useUserTableColumns('dcc.controlledFile.detail.controlledPrintRecords', controlledPrintRecordDefaultColumns)

const trainingStatusDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'departmentName', label: '部门', minWidth: 180 },
  { key: 'traineeName', label: '受训人', minWidth: 220 },
  { key: 'trainingSummaryText', label: '培训摘要', minWidth: 360 }
]
const {
  columns: trainingStatusColumns,
  saving: trainingStatusColumnSaving,
  isColumnVisible: isTrainingStatusColumnVisible,
  getColumnWidthString: getTrainingStatusColumnWidthString,
  getColumnMinWidthString: getTrainingStatusColumnMinWidthString,
  handleHeaderDragend: handleTrainingStatusHeaderDragend,
  saveConfig: saveTrainingStatusColumnConfig
} = useUserTableColumns('dcc.controlledFile.detail.trainingStatus', trainingStatusDefaultColumns)

const signatureTraceDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'traceRole', label: '角色', minWidth: 120 },
  { key: 'actorName', label: '操作人', minWidth: 220 },
  { key: 'approvalCommentText', label: '审批意见', minWidth: 220 },
  { key: 'signedAtText', label: '实际完成时间', width: 180 },
  { key: 'signatureModeText', label: '签名方式', width: 140 },
  { key: 'evidenceStatusText', label: '证据状态', width: 140 },
  { key: 'fileHashText', label: '文件哈希', minWidth: 160 },
  { key: 'fileEvidenceText', label: '盖章文件 / 发布文件证据', minWidth: 260 }
]
const {
  columns: signatureTraceColumns,
  isColumnVisible: isSignatureTraceColumnVisible,
  getColumnWidthString: getSignatureTraceColumnWidthString,
  getColumnMinWidthString: getSignatureTraceColumnMinWidthString,
  handleHeaderDragend: handleSignatureTraceHeaderDragend
} = useUserTableColumns('dcc.controlledFile.detail.signatureTrace', signatureTraceDefaultColumns)

const fourthNodeUpload = reactive({
  stampedPdf: undefined as ControlledFileUploadRespVO | undefined,
  confirmedDirectoryId: undefined as number | undefined,
  selectedDistributionScopes: [] as ControlledFileDistributionScopeVO[],
  stampedLoading: false
})

const docControlDistributionMediumOptions: Array<{
  label: string
  value: ControlledFileDistributionMedium
}> = [
  { label: '电子', value: 'PUBLIC_FOLDER' },
  { label: '纸质', value: 'PAPER' }
]

interface DepartmentTreeOption extends DeptVO {
  children?: DepartmentTreeOption[]
}

const buildDepartmentTreeOptions = (departments: DeptVO[]): DepartmentTreeOption[] => {
  const nodeMap = new Map<number, DepartmentTreeOption>()
  departments.forEach((department) => {
    nodeMap.set(department.id, { ...department, children: [] })
  })
  const roots: DepartmentTreeOption[] = []
  nodeMap.forEach((node) => {
    const parentId = node.parentId
    const parent = parentId ? nodeMap.get(parentId) : undefined
    if (parent) {
      parent.children = parent.children || []
      parent.children.push(node)
    } else {
      roots.push(node)
    }
  })
  nodeMap.forEach((node) => {
    if (!node.children?.length) {
      delete node.children
    }
  })
  return roots
}

const departmentTreeProps = {
  label: 'name',
  children: 'children'
} as const

const docControlDirectoryTreeProps = {
  label: 'name',
  children: 'children',
  disabled: (node: ControlledFileUploadDirectoryNodeVO) => !node.leaf
} as const

const selectedDistributionDepartmentIds = computed<number[]>({
  get: () => fourthNodeUpload.selectedDistributionScopes.map((item) => item.departmentId),
  set: (departmentIds) => {
    const mediumByDepartmentId = new Map(
      fourthNodeUpload.selectedDistributionScopes.map((item) => [
        item.departmentId,
        item.distributionMedium
      ])
    )
    const uniqueDepartmentIds = Array.from(
      new Set(departmentIds.filter((departmentId) => typeof departmentId === 'number'))
    )
    fourthNodeUpload.selectedDistributionScopes = uniqueDepartmentIds.map((departmentId) => ({
      departmentId,
      distributionMedium: mediumByDepartmentId.get(departmentId) || 'PUBLIC_FOLDER'
    }))
    clearActionDialogFieldError('selectedDistributionScopes')
  }
})

const departmentTreeOptions = computed(() => buildDepartmentTreeOptions(departmentList.value))
const controlledPrintReceivingDepartmentOptions = computed(() =>
  Array.from(
    new Set(
      departmentList.value
        .map((department) => String(department.name || '').trim())
        .filter(Boolean)
    )
  )
)
const controlledPrintUseLocationOptions = computed(() => {
  const options = [
    ...controlledPrintRecords.value.map((record) => record.useLocation),
    controlledBrowserDirectoryPath.value === '-' ? '' : controlledBrowserDirectoryPath.value
  ]
  return Array.from(new Set(options.map((item) => String(item || '').trim()).filter(Boolean))).slice(0, 20)
})

const applicantTrainingRecordDialog = reactive({
  visible: false,
  submitting: false,
  uploading: false,
  inlineError: '',
  fieldErrors: {} as Record<string, string>,
  file: undefined as ControlledFileUploadRespVO | undefined
})

const approvalBodyViewerRef = ref<InstanceType<typeof ReviewDocumentPreview>>()
const actionDialog = reactive({
  visible: false,
  passwordFocused: false,
  submitting: false,
  mode: 'approve' as DccApprovalActionMode,
  inlineError: '',
  fieldErrors: {} as Record<string, string>,
  form: {
    password: '',
    reason: ''
  }
})

let actionDialogGeneration = 0
const actionDialogContextKey = computed(() => JSON.stringify([route.fullPath, String(controlledFileId.value),
  String(fileDetail.value?.id || ''), String(approvalTodoTask.value?.id || ''), approvalProcessInstanceId.value,
  actionDialog.mode, String(currentUserId.value)]))

const taskActionReadiness = reactive({
  loading: false,
  ready: false,
  finalApproval: false,
  blockers: [] as ControlledFileTaskReadinessBlockerVO[],
  error: ''
})
let taskActionReadinessRequestSeq = 0

const taskActionDialog = reactive({
  visible: false,
  passwordFocused: false,
  submitting: false,
  mode: 'return' as DccTaskActionMode,
  inlineError: '',
  fieldErrors: {} as Record<string, string>,
  form: {
    password: '',
    reason: '',
    targetTaskDefinitionKey: '',
    assigneeUserId: undefined as number | undefined,
    userIds: [] as number[],
    signType: 'after' as 'before' | 'after'
  }
})

const externalReviewAction = reactive({
  reviewConclusion: '',
  conclusionComment: '',
  outputFile: undefined as ControlledFileUploadRespVO | undefined,
  outputLoading: false
})

const paperDistributionIssueDialog = reactive({
  visible: false,
  submitting: false,
  inlineError: '',
  fieldErrors: {} as Record<string, string>,
  distributionId: undefined as number | undefined,
  form: {
    recipientUserIds: [] as number[]
  }
})

const electronicReceiptDialog = reactive({
  visible: false,
  passwordFocused: false,
  submitting: false,
  confirmCountdownSeconds: 0,
  inlineError: '',
  fieldErrors: {} as Record<string, string>,
  distributionId: undefined as number | undefined,
  recipientId: undefined as number | undefined,
  form: {
    password: '',
    comment: ''
  }
})
const ELECTRONIC_RECEIPT_CONFIRM_COUNTDOWN_SECONDS = 10
let electronicReceiptConfirmCountdownTimer: number | undefined

const controlledPrintDialog = reactive({
  visible: false,
  submitting: false,
  inlineError: '',
  fieldErrors: {} as Record<string, string>,
  form: {
    purpose: '',
    copies: 1,
    receivingDepartment: '',
    useLocation: ''
  }
})
const controlledPrintResultDialog = reactive({
  visible: false,
  record: null as ControlledFilePrintRecordVO | null
})

const obsoleteDialog = reactive({ visible: false })


const publishDialog = reactive({
  visible: false,
  submitting: false,
  inlineError: '',
  reason: '',
  idempotencyKey: '',
  startUserSelectTasks: [] as ProcessInstanceApi.ApprovalNodeInfo[],
  startUserSelectAssignees: {} as Record<string, number[]>
})

const toDccControlledFileStatus = (
  status: ControlledFileVO['status'] | undefined
): DccControlledFileStatus | undefined => {
  const allStatuses: DccControlledFileStatus[] = [
    'DRAFT',
    'PENDING_SUPERVISOR_REVIEW',
    'PENDING_DOC_CONTROL_REVIEW',
    'PENDING_MATRIX_REVIEW',
    'PENDING_MATRIX_APPROVAL',
    'PENDING_DOC_CONTROL_APPROVAL',
    'PENDING_APPLICANT_REWORK',
    'PENDING_APPLICANT_TRAINING_RECORD',
    'READY_TO_PUBLISH',
    'FINALIZING',
    'TRAINING_IN_PROGRESS',
    'PENDING_MANUAL_DISTRIBUTION',
    'ACTIVE',
    'REJECTED',
    'WITHDRAWN',
    'OBSOLETE',
    'SUPERSEDED',
    'FINALIZATION_FAILED'
  ]
  return allStatuses.includes(status as DccControlledFileStatus)
    ? (status as DccControlledFileStatus)
    : undefined
}

const controlledFileId = computed(() => String(route.params.id || ''))
const selectedAttachmentPreviewSource = computed(() =>
  selectedAttachmentPreview.value && controlledFileId.value
    ? buildDccControlledFileAttachmentPreviewSource(
      controlledFileId.value,
      selectedAttachmentPreview.value.attachmentId,
      resolveDetailBodyReadContext()
    )
    : undefined
)
watch(() => [route.fullPath, String(controlledFileId.value), String(fileDetail.value?.id || ''),
  String(approvalTodoTask.value?.id || ''), approvalProcessInstanceId.value, String(currentUserId.value)], () => {
  actionDialogGeneration++
  taskActionReadinessRequestSeq++
  actionDialog.visible = false
  actionDialog.submitting = false
  actionDialog.form.password = ''
  actionDialog.passwordFocused = false
  actionDialog.form.reason = ''
}, { flush: 'sync' })
onBeforeUnmount(() => {
  actionDialogGeneration++
  taskActionReadinessRequestSeq++
  actionDialog.form.password = ''
  actionDialog.passwordFocused = false
})
const fileStatus = computed(() => toDccControlledFileStatus(fileDetail.value?.status))
const obsoleteActionLocked = computed(() => Boolean(activeObsoleteAction.value))
const publishActionLocked = computed(() => Boolean(activePublishAction.value))
const viewerMode = computed(() => isControlledFileViewerMode(route.query as Record<string, unknown>))
const applicationViewMode = computed(() => viewerMode.value && route.query.application === '1'
  && route.query.from === 'approval-center')
const canWithdrawSelectedObsolete = computed(() => applicationViewMode.value
  && isWorkingBrowserDetailCurrent.value && !detailReadSelectionState.value.error
  && detailReadSelectionState.value.selection?.applicationType === 'OBSOLETE'
  && detailReadSelectionState.value.selection?.bpmRound === activeObsoleteAction.value?.bpmProcessInstanceId
  && fileDetail.value?.actionProjection?.canWithdraw === true)
const distributionReadMode = computed(() => route.query.mode === 'distribution-read'
  || route.query.distributionId !== undefined || route.query.recipientId !== undefined)
const isBrowserTraceabilityPage = computed(
  () => String(route.query.traceability || '') === '1'
)
watch(delayedConfirmationIdentity,loadDelayedConfirmation,{flush:'post'})
// 办理页按入口共用布局，不能按审核节点限定，否则会签批准会退回普通详情布局。
const isApprovalUploadHandlingPage = computed(
  () =>
    String(route.query.handling || '') === 'approval' &&
    String(route.query.from || '') === 'approval-center'
)
const reviewOverviewRef = ref<HTMLElement>()
const reviewBodyRef = ref<HTMLElement>()
const reviewBodyContentRef = ref<HTMLElement>()
const reviewTaskRef = ref<HTMLElement>()
const reviewApplicationRef = ref<HTMLElement>()
const reviewRelationsRef = ref<HTMLElement>()
const reviewSections = computed(() => [
  { label: '文件概览', element: () => reviewOverviewRef.value },
  { label: '正文与附件', element: () => reviewBodyRef.value },
  { label: '当前任务', element: () => reviewTaskRef.value },
  { label: '申请与审批', element: () => reviewApplicationRef.value },
  ...(!isExternalReviewProcess.value ? [{ label: '关联文件', element: () => reviewRelationsRef.value }] : [])
])
const isSupervisorReviewPage = computed(() => isApprovalUploadHandlingPage.value
  && (approvalTodoTask.value?.taskDefinitionKey === 'SUPERVISOR_REVIEW'
    || fileDetail.value?.status === 'PENDING_SUPERVISOR_REVIEW'))
const isActualSignoffReviewPage = computed(() => isApprovalUploadHandlingPage.value && isSignoffTask.value && signoffReadyForReview.value)
const actualSignoffStage = computed(() => displayStageProgressList.value.find(stage => stage.stageCode === 'MATRIX_REVIEW'))
const isMatrixApprovalPage = computed(() => isApprovalUploadHandlingPage.value
  && !isExternalReviewProcess.value && approvalTodoTask.value?.taskDefinitionKey === 'MATRIX_APPROVAL')
const isDocControlReviewPage = computed(() => isApprovalUploadHandlingPage.value
  && !isExternalReviewProcess.value && approvalTodoTask.value?.taskDefinitionKey === 'DOC_CONTROL_REVIEW')
const docControlReviewBlockedReason = computed(() => {
  if (approvalLoading.value) return '正在读取当前文控审核任务，请稍候。'
  if (isExternalReviewProcess.value && !checkPermi(['dcc:controlled-file:review'])) return '当前账号缺少文控审核权限。'
  if (!isWorkingBrowserDetailCurrent.value) return '文件或账号上下文已变化，请刷新页面后审核。'
  if (approvalProgressError.value || applicationRoundSelection.value.blockedReason)
    return approvalProgressError.value || applicationRoundSelection.value.blockedReason
  const task = approvalTodoTask.value
  const assignee = task?.assigneeUser?.id ?? task?.assigneeUserId ?? task?.assignee
  if (!task?.id || task.taskDefinitionKey !== 'DOC_CONTROL_REVIEW'
    || task.processInstanceId !== approvalProcessInstanceId.value
    || String(assignee || '') !== String(currentUserId.value || ''))
    return '当前没有分配给您的文控审核任务，请刷新核对。'
  return ''
})
const matrixApprovalStage = computed(() => displayStageProgressList.value.find(stage => stage.stageCode === 'MATRIX_APPROVAL'))
const matrixApprovalBlockedReason = computed(() => {
  if (approvalLoading.value) return '正在读取当前批准任务，请稍候。'
  if (isExternalReviewProcess.value && !checkPermi(['dcc:controlled-file:approve'])) return '当前账号缺少批准权限。'
  if (!isWorkingBrowserDetailCurrent.value) return '文件或账号上下文已变化，请刷新页面后批准。'
  if (approvalProgressError.value || applicationRoundSelection.value.blockedReason)
    return approvalProgressError.value || applicationRoundSelection.value.blockedReason
  const task = approvalTodoTask.value
  const assignee = task?.assigneeUser?.id ?? task?.assigneeUserId ?? task?.assignee
  if (!task?.id || task.taskDefinitionKey !== 'MATRIX_APPROVAL'
    || task.processInstanceId !== approvalProcessInstanceId.value
    || String(assignee || '') !== String(currentUserId.value || ''))
    return '当前没有分配给您的会签批准任务，请刷新核对。'
  return ''
})
const signoffReviewBlockedReason = computed(() => {
  if (approvalLoading.value) return '正在读取当前会签任务，请稍候。'
  if (isExternalReviewProcess.value && !checkPermi(['dcc:controlled-file:review'])) return '当前账号缺少会签权限。'
  if (!isWorkingBrowserDetailCurrent.value) return '文件或账号上下文已变化，请刷新页面后会签。'
  if (approvalProgressError.value || applicationRoundSelection.value.blockedReason)
    return approvalProgressError.value || applicationRoundSelection.value.blockedReason
  return signoffReadyForReview.value ? '' : '当前会签指派状态尚未核验。'
})
const supervisorReviewBlockedReason = computed(() => {
  if (approvalLoading.value) return '正在读取当前审核任务，请稍候。'
  if (isExternalReviewProcess.value && !checkPermi(['dcc:controlled-file:review'])) return '当前账号缺少审核权限，请联系管理员配置主管审核权限。'
  if (!isWorkingBrowserDetailCurrent.value) return '文件或账号上下文已变化，请刷新页面后审核。'
  if (approvalProgressError.value || applicationRoundSelection.value.blockedReason)
    return `${approvalProgressError.value || applicationRoundSelection.value.blockedReason}；请刷新核对本次申请。`
  if (!approvalTodoTask.value || approvalTodoTask.value.taskDefinitionKey !== 'SUPERVISOR_REVIEW')
    return '当前没有分配给您的主管审核任务，请由当前任务的主管办理。'
  return ''
})
const showFullDetailSections = computed(() => !isApprovalUploadHandlingPage.value)
const showDetailManagementActions = computed(
  () =>
    !isBrowserTraceabilityPage.value &&
    (showFullDetailSections.value || fileDetail.value?.status === 'FINALIZATION_FAILED')
)
// 普通详情统一使用新版布局，审批办理保留专用任务布局。
const useControlledDetailLayout = computed(() => isBrowserTraceabilityPage.value || !isApprovalUploadHandlingPage.value)
const isViewedControlledVersionCurrent = computed(() => Boolean(fileDetail.value?.currentActiveVersionNo)
  && fileDetail.value?.currentActiveVersionNo === fileDetail.value?.versionNo)
const controlledDetailTab = ref(route.query.tab === 'version' ? 'version' : 'overview')
const controlledRevisionVisible = ref(false)
const controlledRevisionIntent = ref<RevisionIntent>('PARTIAL')
const canStartControlledRevision = computed(() => isWorkingBrowserDetailCurrent.value && !detailReadSelectionState.value.error
  && !pendingRevisions.value.length && !isExternalReviewProcess.value
  && checkPermi(['dcc:controlled-file:submit', 'dcc:controlled-file:edit']) && canPrepareFileApplication.value
  && ['ACTIVE', 'CONTROLLED_PENDING_EFFECTIVE'].includes(fileDetail.value?.status || ''))
const openControlledRevision = (intent: RevisionIntent) => {
  if (!canStartControlledRevision.value || !ensureCurrentDetailContext()) return
  controlledRevisionIntent.value = intent
  controlledRevisionVisible.value = true
}
watch(() => route.fullPath, () => {
  controlledDetailTab.value = route.query.tab === 'version' ? 'version' : 'overview'
  controlledRevisionVisible.value = false
})
const controlledBrowseRecordsRef = ref<InstanceType<typeof ControlledFileBrowseRecords>>()
const locateControlledTrainingAttachment = async (id: number | string) => {
  controlledDetailTab.value = 'overview'
  await nextTick()
  try { await controlledBrowseRecordsRef.value?.locateTrainingAttachment(id) }
  catch (error) { message.error(error instanceof Error ? error.message : String(error)) }
}
const traceabilityScope = computed(() =>
  resolveControlledFileTraceabilityScope(route.query as Record<string, unknown>)
)
const showLifecycleTraceSections = computed(
  () => showFullDetailSections.value && (!isBrowserTraceabilityPage.value || traceabilityScope.value === 'trace')
)
const showSignatureTraceSections = computed(
  () => showFullDetailSections.value && (!isBrowserTraceabilityPage.value || traceabilityScope.value === 'signature')
)
const canRetryStampPermission = computed(() => checkPermi(['dcc:controlled-file:stamp:retry']))
const fileChangesLocked = computed(() => fileDetail.value?.checkedOut === true)
const rejectedUploadRestartOnly = computed(() => {
  const file = fileDetail.value
  if (!file?.rejectedUploadApplicationId) return false
  const preparedDraft = file.status === 'WORKING' && route.query.restartApplication === '1'
    && String(file.predecessorControlledFileId) === String(file.rejectedUploadApplicationId)
  return !preparedDraft
})
const canEditMetadata = computed(
  () => !viewerMode.value && (showDetailManagementActions.value || useControlledDetailLayout.value) && !fileChangesLocked.value
    && !rejectedUploadRestartOnly.value && hasMetadataEditorRole(userStore.getRoles) && fileDetail.value?.canEditFile === true && hasDccControlledFileActionProjection(fileDetail.value)
)
const currentApprovalApplicationType = computed(() => {
  const scope = approvalProgressScope.value
  if (!scope || scope.fileId !== String(fileDetail.value?.id || '') || scope.bpmRound !== approvalProcessInstanceId.value) return undefined
  return ['UPLOAD', 'REVISION', 'OBSOLETE'].includes(scope.applicationType) ? scope.applicationType : undefined
})
const canShowSignoffAssignment = computed(() => {
  if (viewerMode.value || isBrowserTraceabilityPage.value || !fileDetail.value || !isSignoffTask.value
    || (isExternalReviewProcess.value && !checkPermi(['dcc:controlled-file:review'])) || !currentApprovalApplicationType.value) return false
  const task = approvalTodoTask.value
  const assignee = task?.assigneeUser?.id ?? task?.assigneeUserId ?? task?.assignee
  if (!task?.id || task.taskDefinitionKey !== 'MATRIX_REVIEW' || task.processInstanceId !== approvalProcessInstanceId.value
    || String(assignee || '') !== String(currentUserId.value || '')) return false
  if (signoffAssignmentState.value?.fileId === String(fileDetail.value.id)
    && signoffAssignmentState.value.taskId === String(task.id) && signoffAssignmentState.value.assigned) return false
  if (showDetailManagementActions.value) return true
  const read = applicationApprovalRead.value
  return isApprovalUploadHandlingPage.value && read?.contextKey === applicationRoundContextKey.value && !read.error
    && read.processInstanceId === task.processInstanceId && (!read.taskId || read.taskId === String(task.id))
    && !applicationRoundSelection.value.blockedReason
    && applicationRoundSelection.value.primaryBpmRound === approvalProcessInstanceId.value
})
const approvalHandlingTrainingText = computed(() => {
  if (approvalProgressScope.value?.applicationType === 'EXTERNAL_REVIEW') return '按外来文件评审流程办理'
  if (!currentApprovalApplicationType.value) return '本次申请身份尚未核验'
  const scope = approvalProgressScope.value
  const reason = getNativeApprovalFlowUnavailableReason(scope)
  if (reason) return reason
  if (scope?.applicationType === 'OBSOLETE') return '无需培训（作废流程批准后结束）'
  return scope?.flowContract?.needTraining ? '需要培训' : '无需培训'
})

const lifecycleProjectionRepairVisible = ref(false)
const canInspectLifecycleProjection = computed(() => !viewerMode.value && showDetailManagementActions.value && !fileChangesLocked.value && Boolean(fileDetail.value)
  && userStore.getRoles.includes(DOC_CONTROL_ROLE_CODE)
  && ['dcc:controlled-file:query', 'dcc:controlled-file:update', 'dcc:controlled-file:category:manage'].every(permission => checkPermi([permission])))
const readLifecycleProjectionRepairContextKey = () => JSON.stringify([route.fullPath, String(fileDetail.value?.id || ''), String(currentUserId.value), String(getVisitTenantId() || getTenantId() || '')])
const lifecycleProjectionRepairContextKey = computed(readLifecycleProjectionRepairContextKey)
const openLifecycleProjectionRepair = () => {
  if (!canInspectLifecycleProjection.value) { message.warning('当前入口不允许校验生命周期投影'); return }
  lifecycleProjectionRepairVisible.value = true
}
const handleLifecycleProjectionRepaired = async (context: { fileId: string; contextKey: string }) => {
  if (context.fileId !== String(fileDetail.value?.id) || context.contextKey !== readLifecycleProjectionRepairContextKey()) return
  message.success('共享生命周期投影已维护')
  try { await reloadAll() }
  catch (cause) { message.warning(`共享投影已维护，但详情刷新失败：${cause instanceof Error ? cause.message : String(cause)}`) }
}
const detailActionState = computed(() => getDetailActionState(fileDetail.value))
const controlledDownloadAllowed = computed(() => checkPermi(['dcc:controlled-file:edit'])
  && fileDetail.value?.canDownload === true && isDccControlledFileActionAllowed(fileDetail.value, 'DOWNLOAD'))
const checkoutDownloadAllowed = computed(() => !viewerMode.value && showDetailManagementActions.value
  && route.query.management === '1' && isWorkingBrowserDetailCurrent.value && fileDetail.value?.canDownloadCheckedOut === true)
const controlledDownloadLoading = ref(false)
const hasControlledPrintMenuPermission = computed(() => checkPermi(['dcc:controlled-file:print', 'dcc:controlled-file:edit']))
const controlledPrintAllowed = computed(
  () => detailActionState.value.canPrint && hasControlledPrintMenuPermission.value
)
const approvalHistoryPrintAllowed = computed(
  () => checkPermi(['dcc:controlled-file:edit']) && fileDetail.value?.canPrintApprovalHistory === true
)
const approvalHistoryExportAllowed = computed(
  () => checkPermi(['dcc:controlled-file:edit']) && fileDetail.value?.canExportApprovalHistory === true
)
const controlledPrintPermissionHintVisible = computed(
  () => Boolean(fileDetail.value) && !controlledPrintAllowed.value
)
const controlledPrintPermissionHintTitle = computed(() =>
  hasControlledPrintMenuPermission.value ? '当前文件暂不可受控打印' : '无受控打印权限'
)
const controlledPrintPermissionHintDescription = computed(() => {
  if (!fileDetail.value) {
    return ''
  }
  if (!hasControlledPrintMenuPermission.value) {
    return '当前账号缺少受控打印或全局编辑菜单权限，页面已隐藏受控打印入口。'
  }
  if (!isCurrentActiveVersion.value) {
    return '受控打印仅允许 master 指向的当前受控 ACTIVE 版本；历史版或候选版不能打印。'
  }
  return '后端动作投影未允许本文件受控打印，请核对项目及文件类型编辑授权和当前受控版本状态。'
})
const buildDccActionProjectionMessage = (
  activeAction: FormInstanceVO | null,
  activeError: string,
  actionLabel: string,
  defaultMessage: string
) => {
  if (activeAction) {
    const processInfo = activeAction.bpmProcessInstanceId
      ? `，流程 ${activeAction.bpmProcessInstanceId}`
      : ''
    return `当前文件已有${actionLabel} ${activeAction.instanceCode || activeAction.id} 正在审批${processInfo}，审批完成、驳回或撤回后才可再次发起。`
  }
  return activeError || defaultMessage
}
const canSubmitObsoleteAction = computed(
  () => !fileChangesLocked.value && dccObsoleteActionProjection.value.allowed
)
const canSubmitPublishAction = computed(
  () => !fileChangesLocked.value && dccPublishActionProjection.value.allowed
)
const dccObsoleteActionProjection = computed(() => {
  const blockerMessage = buildDccActionProjectionMessage(
    activeObsoleteAction.value,
    activeObsoleteActionError.value,
    '作废申请',
    '后端动作投影未允许作废申请。'
  )
  return resolveControlledActionProjection({
    actionCode: 'DCC_OBSOLETE',
    actionLabel: '作废申请',
    allowed: detailActionState.value.canObsolete,
    locked: Boolean(activeObsoleteActionError.value),
    pending: Boolean(activeObsoleteAction.value),
    pendingInstanceId: activeObsoleteAction.value?.id,
    pendingStatus: activeObsoleteAction.value?.status,
    effectStatus: activeObsoleteAction.value?.status === 'EFFECT_FAILED_PENDING' ? 'EFFECT_FAILED_PENDING' : undefined,
    lockReason: activeObsoleteActionError.value || undefined,
    disabledReason: blockerMessage
  })
})
const dccPublishActionProjection = computed(() => {
  const blockerMessage = buildDccActionProjectionMessage(
    activePublishAction.value,
    activePublishActionError.value,
    '生效申请',
    '后端动作投影未允许生效申请。'
  )
  return resolveControlledActionProjection({
    actionCode: 'DCC_PUBLISH',
    actionLabel: '生效申请',
    allowed: detailActionState.value.canPublish,
    locked: Boolean(activePublishActionError.value),
    pending: Boolean(activePublishAction.value),
    pendingInstanceId: activePublishAction.value?.id,
    pendingStatus: activePublishAction.value?.status,
    effectStatus: activePublishAction.value?.status === 'EFFECT_FAILED_PENDING' ? 'EFFECT_FAILED_PENDING' : undefined,
    lockReason: activePublishActionError.value || undefined,
    disabledReason: blockerMessage
  })
})
const detailActionProjectionMessages = computed(() =>
  [
    ...detailActionState.value.blockerMessages,
    dccObsoleteActionProjection.value,
    dccPublishActionProjection.value
  ]
    .filter((state) =>
      typeof state === 'string' ? Boolean(state) : state.projectionMissing || state.effectFailedPending
    )
    .map((state) => (typeof state === 'string' ? state : state.blockerMessage))
    .filter((message, index, messages) => Boolean(message) && messages.indexOf(message) === index)
)
const obsoleteActionLockTitle = computed(() => {
  if (activeObsoleteAction.value) {
    return '作废申请审批中'
  }
  return '作废动作暂不可用'
})
const obsoleteActionLockDescription = computed(() => {
  return dccObsoleteActionProjection.value.blockerMessage
})
const publishActionLockTitle = computed(() => {
  if (activePublishAction.value) {
    return '生效申请审批中'
  }
  return '生效动作暂不可用'
})
const publishActionLockDescription = computed(() => {
  return dccPublishActionProjection.value.blockerMessage
})
const isCurrentFileRequester = computed(() => {
  const userId = toExactUserId(currentUserId.value)
  return userId !== undefined && userId === toExactUserId(fileDetail.value?.requesterId)
})
const canWithdraw = computed(
  () =>
    isWorkingBrowserDetailCurrent.value &&
    checkPermi(['dcc:controlled-file:submit', 'dcc:controlled-file:edit']) &&
    isDccControlledFileWithdrawableStatus(fileStatus.value) &&
    (!detailReadSelectionState.value.selection?.bpmRound
      || detailReadSelectionState.value.selection.bpmRound === fileDetail.value?.processInstanceId) &&
    isCurrentFileRequester.value &&
    fileDetail.value?.actionProjection?.canWithdraw === true &&
    isDccControlledFileActionAllowed(fileDetail.value, 'WITHDRAW')
)
const canUploadApplicantTrainingRecord = computed(
  () =>
    fileStatus.value === 'PENDING_APPLICANT_TRAINING_RECORD' &&
    Boolean(fileDetail.value?.needTraining) &&
    isDccControlledFileActionAllowed(fileDetail.value, 'UPLOAD_TRAINING_RECORD')
)
const canHandleWithdrawnFlow = computed(
  () =>
    fileStatus.value === 'WITHDRAWN' &&
    isCurrentFileRequester.value &&
    !fileDetail.value?.supersededByFileId &&
    (isDccControlledFileActionAllowed(fileDetail.value, 'DELETE_WITHDRAWN_FLOW')
      || isDccControlledFileActionAllowed(fileDetail.value, 'RESUBMIT_WITHDRAWN_FLOW'))
)
const canDeleteWithdrawnFlow = computed(() => canHandleWithdrawnFlow.value
  && isDccControlledFileActionAllowed(fileDetail.value, 'DELETE_WITHDRAWN_FLOW'))
const canResubmitWithdrawnFlow = computed(() => canHandleWithdrawnFlow.value
  && isDccControlledFileActionAllowed(fileDetail.value, 'RESUBMIT_WITHDRAWN_FLOW'))
const canOpenBpmDetail = computed(
  () =>
    Boolean(route.query.taskId) ||
    Boolean(fileDetail.value?.processInstanceId) ||
    Boolean(activeObsoleteAction.value?.bpmProcessInstanceId) ||
    Boolean(activePublishAction.value?.bpmProcessInstanceId)
)
const detailMoreActionLoading = computed(
  () => processPrintLoading.value || processExportLoading.value
)
const detailDangerActionLoading = computed(
  () =>
    withdrawLoading.value ||
    deleteWithdrawnLoading.value ||
    resubmitWithdrawnLoading.value ||
    retryStampLoading.value
)
const originalReleaseApprovalStages: Array<{
  stageCode: DccTaskStageProgress['stageCode']
  stageName: string
  stageOrder: number
}> = [
  { stageCode: 'DOC_CONTROL_REVIEW', stageName: '文控审核', stageOrder: 1 },
  { stageCode: 'MATRIX_REVIEW', stageName: '会签审核', stageOrder: 2 },
  { stageCode: 'MATRIX_APPROVAL', stageName: '会签批准', stageOrder: 3 },
  { stageCode: 'DOC_CONTROL_APPROVAL', stageName: '文控批准', stageOrder: 4 }
]

const buildEmptyOriginalReleaseStage = (
  stage: (typeof originalReleaseApprovalStages)[number]
): DccTaskStageProgress => ({
  ...stage,
  totalCount: 0,
  approvedCount: 0,
  rejectedCount: 0,
  runningCount: 0,
  waitingCount: 0,
  completionText: '0/0',
  sameLayerHint: '待解析审批配置',
  isCurrent: false,
  isCompleted: false,
  isPending: true
})

const displayStageProgressList = computed(() => {
  if (!approvalProgressScope.value) return []
  if (approvalProgressScope.value.applicationType !== 'LEGACY') return stageProgressList.value
  const progressMap = new Map(stageProgressList.value.map((item) => [item.stageCode, item]))
  return originalReleaseApprovalStages.map(
    (stage) => progressMap.get(stage.stageCode) || buildEmptyOriginalReleaseStage(stage)
  )
})
const currentStage = computed(() => displayStageProgressList.value.find((item) => item.isCurrent))
const currentStageLabel = computed(() => currentStage.value?.stageName || '-')
const isCurrentActiveVersion = computed(() => {
  if (fileDetail.value?.status !== 'ACTIVE') {
    return false
  }
  const activeVersionNo = String(fileDetail.value?.currentActiveVersionNo || '').trim()
  const currentVersionNo = String(fileDetail.value?.versionNo || '').trim()
  return !activeVersionNo || activeVersionNo === currentVersionNo
})
const currentSignerLabel = computed(() => {
  const user = userStore.getUser
  return user?.nickname || user?.username || '-'
})
const actionDialogSubmitFlowText = computed(() => {
  if (approvalTodoTask.value?.taskDefinitionKey === 'MATRIX_APPROVAL') {
    if (actionDialog.mode === 'reject') {
      return '本轮审批结束，保留正文、意见和签名记录。申请人修改后重新提交，开启新一轮审批。'
    }
    // 批准合同可能要求全部或任一批准人完成，提交前不按人数预测下一节点。
    return '提交后按本轮批准规则及实际进度流转，请以本次签名提交结果为准。'
  }
  if (actionDialog.mode === 'reject') {
    return '驳回后由申请人修改并重新提交。'
  }
  if (approvalTodoTask.value?.taskDefinitionKey === 'MATRIX_REVIEW' && !canShowSignoffAssignment.value) {
    const stages = displayStageProgressList.value
    const index = stages.findIndex(stage => stage.stageCode === 'MATRIX_REVIEW')
    const stage = stages[index]
    if (!stage || stage.totalCount < 1) return '会签进度尚未核验，请重新读取本轮任务。'
    if (stage.totalCount - stage.approvedCount > 1) return '本次通过后，仍需等待其他会签人完成会签。'
    return stages[index + 1] ? `下一节点：${stages[index + 1].stageName}` : '未能确认下一流程节点，请核对本轮审批流程。'
  }
  if (approvalTodoTask.value?.taskDefinitionKey === 'SUPERVISOR_REVIEW') {
    const stages = displayStageProgressList.value
    const index = stages.findIndex(stage => stage.stageCode === 'SUPERVISOR_REVIEW')
    return index >= 0 && stages[index + 1]
      ? `下一节点：${stages[index + 1].stageName}`
      : '未能确认下一流程节点，请核对本轮审批流程。'
  }
  return '本次提交后，请在当前任务查看最新处理进度。'
})
const getStageRouteSnapshot = (stage: ApprovalProgressStage) => {
  if (approvalProgressScope.value?.bpmRound !== fileDetail.value?.processInstanceId) return undefined
  return fileDetail.value?.routeSnapshots?.find(
    (snapshot) =>
      snapshot.stageCode === stage.stageCode ||
      (approvalProgressScope.value?.applicationType === 'LEGACY' && (snapshot.stageOrder ?? snapshot.stageNo) === stage.stageOrder)
  )
}
const getStageTasks = (stage: ApprovalProgressStage) =>
  approvalTaskList.value.filter((task) => task.taskDefinitionKey === stage.stageCode)
const readStageTaskField = (task: DccTaskLike, keys: string[]) => {
  const record = task as DccTaskLike & Record<string, unknown>
  for (const key of keys) {
    const value = record[key]
    if (value !== undefined && value !== null && value !== '') {
      return value
    }
  }
  return undefined
}
const formatStageProgressActors = (stage: ApprovalProgressStage) => {
  const taskActorIds = getStageTasks(stage)
    .map((task) => Number(task.assigneeUserId ?? task.assignee ?? task.assigneeUser?.id ?? task.ownerUser?.id))
    .filter((id) => Number.isFinite(id) && id > 0)
  const uniqueTaskActorIds = Array.from(new Set(taskActorIds))
  if (uniqueTaskActorIds.length) {
    return resolveUserNames(uniqueTaskActorIds)
  }
  return resolveUserNames(getStageRouteSnapshot(stage)?.resolvedUserIds || [])
}
const formatStageProgressTime = (stage: ApprovalProgressStage) => {
  const timeValue = getStageTasks(stage)
    .map((task) =>
      readStageTaskField(task, ['endTime', 'finishTime', 'completeTime', 'updateTime', 'createTime'])
    )
    .find(Boolean)
  return formatControlledFileDateTime(timeValue as string | number | Date | undefined)
}
const getStageSignatures = (stage: ApprovalProgressStage) =>
  (fileDetail.value?.signatureSummaries || []).filter((signature) =>
    approvalProgressScope.value?.applicationType === 'LEGACY'
      ? String(signature.meaningCode || '').startsWith(stage.stageCode)
      : getStageTasks(stage).some(task => task.id === signature.taskId && task.processInstanceId === approvalProgressScope.value?.bpmRound)
  )
const formatStageSignatureStatus = (stage: ApprovalProgressStage) => {
  if (['APPLICANT_TRAINING_RECORD', 'CONTROLLED', 'DISTRIBUTED'].includes(stage.stageCode)) {
    const scope = approvalProgressScope.value, file = fileDetail.value
    if (!scope || scope.applicationType === 'LEGACY' || scope.applicationType === 'OBSOLETE' || !file
      || scope.fileId !== String(file.id) || scope.bpmRound !== approvalProcessInstanceId.value
      || scope.bpmRound !== file.processInstanceId
      || !isWorkingBrowserDetailCurrent.value) return '阶段证据未记录'
    if (stage.stageCode === 'APPLICANT_TRAINING_RECORD') {
      if (scope.flowContract?.needTraining !== true || typeof file.trainingRecordAvailable !== 'boolean') return '阶段证据未记录'
      return file.trainingRecordAvailable ? '线下培训记录已上传' : '等待本次上传人上传线下培训记录'
    }
    if (stage.stageCode === 'CONTROLLED') return file.controlledTime ? '受控记录已生成' : '等待生成受控记录'
    if (file.distributedTime) return '下发记录已保存'
    if (scope.flowContract?.flowRule === 'PUBLIC_V5_TRAINING_AFTER_DOCUMENT_CONTROL')
      return file.activatedTime ? '等待系统自动下发' : '受控并生效后自动下发'
    return '等待文控下发'
  }
  const signatureCount = getStageSignatures(stage).length
  if (signatureCount > 0) {
    return `${signatureCount} 条签名证据`
  }
  if (stage.isCompleted) {
    return '已完成，签名证据待同步'
  }
  if (stage.isCurrent) {
    return '待当前节点签名'
  }
  return '待进入节点'
}
const formatDetailPath = (items: Array<string | null | undefined>) => {
  const parts = items.map((item) => item?.trim()).filter((item): item is string => Boolean(item))
  return parts.length ? parts.join(' / ') : '-'
}
const currentDccProjectCodeText = computed(() =>
  formatDetailPath([fileDetail.value?.projectName, fileDetail.value?.projectCode])
);
const currentFileTypeTaxonomyText = computed(() =>
  formatDetailPath([
    fileDetail.value?.fileTypeLevel1,
    fileDetail.value?.fileTypeLevel2,
    fileDetail.value?.fileTypeLevel3,
    fileDetail.value?.fileTypeLevel4,
    fileDetail.value?.fileTypeLevel5
  ])
);
const controlledBrowserDirectoryPath = computed(() => {
  const formalDirectoryPath = fileDetail.value?.directoryPath?.trim()
  if (formalDirectoryPath) {
    return formalDirectoryPath
  }
  const directoryId = fileDetail.value?.directoryId
  if (!directoryId) {
    return '-'
  }
  return directoryPathMap.value.get(directoryId) || directoryNameMap.value.get(directoryId) || '-'
});
const publishedFileBusinessText = computed(() =>
  fileDetail.value?.publishedArtifactAvailable ? '发布文件：可用' : '发布文件：缺失或尚未生成'
);
const stampedFileBusinessText = computed(() =>
  fileDetail.value?.stampedArtifactAvailable ? '盖章文件：可用' : '盖章文件：缺失或尚未生成'
);
const currentActiveVersionSourceText = computed(() => {
  const file = fileDetail.value
  if (!file) {
    return '-'
  }
  const activeVersionNo = String(file.currentActiveVersionNo || '').trim()
  const currentVersionNo = String(file.versionNo || '').trim()
  if (file.status === 'ACTIVE' && activeVersionNo && activeVersionNo === currentVersionNo) {
    return `master 当前生效版本 ${getDccVersionDisplayText(currentVersionNo)}`
  }
  if (file.status === 'ACTIVE' && !activeVersionNo) {
    return `当前详情 ACTIVE 版本 ${getDccVersionDisplayText(currentVersionNo)}`
  }
  return `非受控浏览当前受控版本：${getDetailStatusLabel(file.status)}`
});
const publishVisibilityScopeText = computed(() => {
  const file = fileDetail.value
  if (!file) {
    return '-'
  }
  const categoryText = categoryNameMap.value.get(file.categoryId) || `类别 #${file.categoryId}`
  const directoryText = controlledBrowserDirectoryPath.value
  const projectText = currentDccProjectCodeText.value
  return `类别：${categoryText}；目录：${directoryText}；项目：${projectText}；可见范围以受控浏览 VIEW 权限矩阵为准。`
});

const openControlledBrowserLocation = () => {
  if (!ensureCurrentDetailContext()) return
  if (!fileDetail.value) {
    return
  }
  const context = resolveDetailBodyReadContext()
  window.open(buildControlledFileViewerPath(controlledFileId.value, 'controlled-browser', route.fullPath,
    serializeDccBodyReadContext(controlledFileId.value, context)), '_blank')
}

const openTraceFileEvidence = (row: SignatureTraceRow) => {
  if (!ensureCurrentDetailContext()) return
  if (!row.hasFileEvidence) {
    message.warning('当前节点暂无盖章/发布文件证据。')
    return
  }
  const context = resolveDetailBodyReadContext()
  window.open(buildControlledFileViewerPath(controlledFileId.value, 'signature-trace', route.fullPath,
    serializeDccBodyReadContext(controlledFileId.value, context)), '_blank')
}

interface SignatureTraceRow {
  traceRole: string
  actorName: string
  approvalCommentText: string
  signedAtText: string
  signature?: ControlledFileSignatureSummaryVO
  signatureModeText: string
  evidenceStatusText: string
  fileHashText: string
  fileEvidenceText: string
  hasFileEvidence: boolean
}

const formatSignatureTraceComment = (comment?: string | null) => {
  return getDccSignatureOpinionLabel(comment)
}

const buildSignatureTraceFileEvidenceText = () => {
  const file = fileDetail.value
  const evidenceParts = [
    file?.publishedArtifactAvailable ? '发布件可用' : '',
    file?.stampedArtifactAvailable ? '盖章件可用' : ''
  ].filter(Boolean)
  return evidenceParts.length ? evidenceParts.join('；') : '-'
}

const hasSignatureTraceFileEvidence = () =>
  Boolean(fileDetail.value?.publishedArtifactAvailable || fileDetail.value?.stampedArtifactAvailable)

const buildSignatureTraceRow = (signature: ControlledFileSignatureSummaryVO): SignatureTraceRow => ({
  traceRole: ['ACTIVE', 'CONTROLLED_PENDING_EFFECTIVE', 'SUPERSEDED', 'OBSOLETE'].includes(fileDetail.value?.status || '')
    ? resolveRecordedSignatureDuty(signature, fileDetail.value)
    : resolveSignatureDuty(signature, approvalTaskList.value, approvalProgressScope.value),
  actorName: getSignatureActorSummary(signature),
  approvalCommentText: formatSignatureTraceComment(signature.comment),
  signature,
  signedAtText: signatureRecordSignedAt(signature.businessOccurredAt ?? signature.signedAt, false),
  signatureModeText: signature.signatureMode || signature.authenticationMethod || '-',
  evidenceStatusText: getSignatureEvidenceStatusLabel(signature.evidenceStatus),
  fileHashText: signature.controlledCopyHashShort || signature.sourceFileHashShort || signature.evidenceHashShort || '-',
  fileEvidenceText: buildSignatureTraceFileEvidenceText(),
  hasFileEvidence: hasSignatureTraceFileEvidence()
})

const signatureTraceRows = computed<SignatureTraceRow[]>(() => {
  const file = fileDetail.value
  if (!file) {
    return []
  }
  const rows: SignatureTraceRow[] = []
  if (file.requesterId) {
    rows.push({
      traceRole: '上传人',
      actorName: userNameMap.value.get(file.requesterId) || '用户姓名未记录',
      approvalCommentText: '-',
      signedAtText: formatControlledFileDateTime(file.submittedTime),
      signatureModeText: '上传提交',
      evidenceStatusText: '-',
      fileHashText: '-',
      fileEvidenceText: buildSignatureTraceFileEvidenceText(),
      hasFileEvidence: hasSignatureTraceFileEvidence()
    })
  }
  rows.push(...(fileDetail.value?.signatureSummaries || []).map(buildSignatureTraceRow))
  return rows
})
const pagedSignatureTraceRows = computed(() =>
  getPagedDetailRows(
    signatureTraceRows.value,
    signatureTraceListState.pageNo,
    signatureTraceListState.pageSize
  )
)
const currentStageSameLayerHint = computed(() =>
  currentStage.value
    ? `${currentStage.value.completionText} 已完成，${currentStage.value.sameLayerHint}`
    : '当前没有待处理的审批阶段'
)
const detailHandlingSummary = computed(() => {
  const file = fileDetail.value
  if (!file) {
    return {
      nextStep: '-',
      responsibilityHint: '-'
    }
  }
  if (file.status === 'WITHDRAWN' && file.processDefinitionKey === 'dcc-controlled-file-revision'
    && file.processInstanceId?.trim() && !file.supersededByFileId) {
    return { nextStep: '已撤回，请点击“发起局部变更”或“发起换版变更”，核对后重新提交，无需再次检出 / 检入',
      responsibilityHint: '责任：原申请人；按本次选择发起新申请，原撤回记录及签名历史保留' }
  }
  if (approvalProgressScope.value && approvalProgressScope.value.applicationType !== 'LEGACY') {
    const stage = currentStage.value
    if (stage) {
      const duties: Record<string, string> = { MATRIX_REVIEW_ASSIGN: '部门负责人', MATRIX_REVIEW: '实际会签人', MATRIX_APPROVAL: '矩阵批准人',
        APPLICANT_TRAINING_RECORD: '文件编制人（本次上传人）上传线下培训记录', DOC_CONTROL_REVIEW: '文控审核人', CONTROLLED: '系统受控处理', DISTRIBUTED: '文控下发' }
      return { nextStep: `等待${stage.stageName}`, responsibilityHint: `责任：${duties[stage.stageCode] || '本轮职责未记录'}` }
    }
    if (approvalProgressScope.value.applicationType === 'OBSOLETE' && displayStageProgressList.value.every(item => item.isCompleted)) {
      return { nextStep: '本次作废流程已结束', responsibilityHint: '原申请及签名保留追溯' }
    }
    if (file.status === 'CONTROLLED_PENDING_EFFECTIVE') return { nextStep: '已受控，按预设生效日期生效', responsibilityHint: '生效前不得作为执行文件' }
  }
  if (file.status === 'ACTIVE' && file.canDownload === false) {
    return { nextStep: '可查看当前受控版本', responsibilityHint: '责任：使用部门' }
  }
  return getControlledFileHandlingSummary({
    status: file.status,
    rejectReason: file.rejectReason,
    finalizationError: file.finalizationError,
    modifying: file.modifying,
    supersededByFileId: file.supersededByFileId,
    hasPendingTrainingAcknowledgement: file.hasPendingTrainingAcknowledgement
  })
})
const detailBlockingReason = computed(
  () => fileDetail.value?.finalizationError || fileDetail.value?.rejectReason || '-'
)
const detailLifecycleTimelineItems = computed(() =>
  buildDetailLifecycleTimelineItems(fileDetail.value, {
    userNameMap: userNameMap.value,
    deptNameMap: deptNameMap.value
  })
)
const versionHistoryById = computed(
  () => new Map((fileDetail.value?.versionHistory || []).map((item) => [String(item.id), item]))
)
const getVersionHistoryIdentityText = (version: ControlledFileVersionHistoryVO) => {
  const identityParts = [
    version.fileNumber,
    version.versionNo ? `版本 ${getDccVersionDisplayText(version.versionNo)}` : '',
    version.title,
    version.revisionAttemptNo == null ? '' : `升版尝试 ${version.revisionAttemptNo}`
  ].filter((item): item is string => Boolean(item))
  return identityParts.length ? identityParts.join(' · ') : '版本展示信息未记录'
}
const getVersionChangeReasonText = (version: ControlledFileVersionHistoryVO) => {
  const remark = String(version.remark || '').trim()
  return String(version.changeDescription || '').trim() || remark || '-'
}
const shortVersionHash = (value?: string | null) => value ? String(value).slice(0, 12) : '-'
const getVersionSourceTraceText = (version: ControlledFileVersionHistoryVO) => [
  version.predecessorControlledFileId ? `直接来源 #${version.predecessorControlledFileId}` : '初始版本',
  version.revisionBaseActiveControlledFileId
    ? `创建时正式基线 #${version.revisionBaseActiveControlledFileId}`
    : ''
].filter(Boolean).join('；')
const getVersionOperatorText = (version: ControlledFileVersionHistoryVO) => {
  const actor = version.submitterId
    ? userNameMap.value.get(version.submitterId) || '用户姓名未记录'
    : '-'
  if (version.submittedTime != null) return `${actor}；提交：${formatControlledFileDateTime(version.submittedTime)}`
  if (version.createTime != null) return `${actor}；创建：${formatControlledFileDateTime(version.createTime)}`
  return `${actor}；时间未记录`
}
const getVersionHashText = (version: ControlledFileVersionHistoryVO) =>
  `${shortVersionHash(version.previousSourceSha256)} -> ${shortVersionHash(version.sourceSha256)}`
const getVersionApprovalResultText = (version: ControlledFileVersionHistoryVO) => {
  if (version.finalizationError) return `生效失败：${version.finalizationError}`
  if (version.rejectReason) return `审批驳回：${version.rejectReason}`
  if (version.status === 'PENDING_DELAYED_EFFECTIVE_CONFIRM' || version.status === 'CONTROLLED_PENDING_EFFECTIVE') {
    return getDetailStatusLabel(version.status)
  }
  if (version.effectiveTime) return `已生效：${formatControlledFileDateTime(version.effectiveTime)}`
  if (version.publishedTime) return `已发布：${formatControlledFileDateTime(version.publishedTime)}`
  if (version.approvedTime) return `已批准：${formatControlledFileDateTime(version.approvedTime)}`
  return getDetailStatusLabel(version.status)
}
const getSuccessorVersionSummary = (version: ControlledFileVersionHistoryVO) => {
  const successorId = String(version.supersededByFileId || '').trim()
  if (!successorId) {
    return '无后继版本'
  }
  const successor = versionHistoryById.value.get(successorId)
  return successor ? getVersionHistoryIdentityText(successor) : '后继版本记录未找到，请联系管理员核对。'
}
const versionHistoryRows = computed(() =>
  (fileDetail.value?.versionHistory || []).map((version) => ({
    ...version,
    changeReasonText: getVersionChangeReasonText(version),
    sourceTraceText: getVersionSourceTraceText(version),
    operatorText: getVersionOperatorText(version),
    hashText: getVersionHashText(version),
    approvalResultText: getVersionApprovalResultText(version),
    successorVersionSummary: getSuccessorVersionSummary(version)
  }))
)
const pagedVersionHistoryRows = computed(() =>
  getPagedDetailRows(
    versionHistoryRows.value,
    versionHistoryListState.pageNo,
    versionHistoryListState.pageSize
  )
)
const supersededPredecessorVersions = computed(() => {
  const currentId = String(fileDetail.value?.id || '').trim()
  if (!currentId) {
    return []
  }
  return (fileDetail.value?.versionHistory || []).filter(
    (version) =>
      version.status === 'SUPERSEDED' &&
      String(version.supersededByFileId || '').trim() === currentId
  )
})
const publishCompletionSummaryMode = computed(() => {
  const file = fileDetail.value
  if (!file?.processInstanceId?.trim()) return 'UNKNOWN'
  if (['dcc-controlled-file-upload', 'dcc-controlled-file-revision'].includes(file.processDefinitionKey || '')) return 'NATIVE'
  if (['dcc-controlled-file-approval', 'dcc-external-file-review'].includes(file.processDefinitionKey || '')) return 'LEGACY'
  return 'UNKNOWN'
})
const publishCompletionSummaryTitle = computed(() => publishCompletionSummaryMode.value === 'NATIVE' ? '受控与生效结果' : '发布完成结果')
const publishCompletionSummaryDescription = computed(() => publishCompletionSummaryMode.value === 'NATIVE'
  ? '受控与生效分别记录 · 新版生效时旧版自动作废 · master 当前执行受控版本 · 受控浏览落位 · 可见范围说明'
  : '新版 ACTIVE · 旧版 SUPERSEDED · master 当前生效版本 · 受控浏览落位 · 可见范围说明')
const buildNativePublishCompletionSummary = (file: ControlledFileVO) => {
  const currentVersionNo = String(file.versionNo || '').trim()
  const activeVersionNo = String(file.currentActiveVersionNo || '').trim()
  const predecessors = (file.versionHistory || []).filter(version => version.status === 'OBSOLETE'
    && String(version.supersededByFileId || '') === String(file.id))
  return [
    { key: 'new-active', label: '查看版本已生效', value: `${getDccVersionDisplayText(currentVersionNo)} / ${getDetailStatusLabel(file.status)}`,
      description: `受控：${file.controlledTime || '未记录'}；预设生效日期：${file.effectiveDate || '未记录'}；实际生效：${file.effectiveTime || '未记录'}；日常启用：${file.activatedTime || '未记录'}`,
      ok: file.status === 'ACTIVE' && Boolean(file.effectiveTime && file.controlledTime && file.activatedTime) },
    { key: 'old-obsolete', label: '旧版自动作废',
      value: predecessors.length ? predecessors.map(getVersionHistoryIdentityText).join('；') : '未记录由本版本生效而作废的旧版',
      description: '新版生效时，旧版自动作废；新版提前受控时旧执行版本保持可执行。', ok: predecessors.length > 0 },
    { key: 'master-current', label: 'master 当前执行受控版本',
      value: activeVersionNo ? `已指向 ${getDccVersionDisplayText(activeVersionNo)}` : '详情未返回 master 当前执行版本号',
      description: '仅按正式 master 当前执行版本号核对，不由查看版本 ACTIVE 状态推断。',
      ok: file.status === 'ACTIVE' && Boolean(activeVersionNo) && activeVersionNo === currentVersionNo },
    { key: 'controlled-browser-landed', label: '受控浏览落位',
      value: `目录：${controlledBrowserDirectoryPath.value}；发布件：${file.publishedArtifactAvailable ? '可用' : '缺失'}；盖章件：${file.stampedArtifactAvailable ? '可用' : '缺失'}`,
      description: '受控目录、发布文件和盖章文件的可用性来自正式详情事实。',
      ok: Boolean(file.publishedArtifactAvailable && file.stampedArtifactAvailable) },
    { key: 'visibility-scope', label: '可见范围说明', value: publishVisibilityScopeText.value,
      description: '按分类、目录、项目和 VIEW 权限矩阵决定可见范围。', ok: true }
  ]
}
const isPublishCompletionSummaryVisible = computed(() => {
  const file = fileDetail.value
  if (!file || file.status !== 'ACTIVE' || publishCompletionSummaryMode.value === 'UNKNOWN') {
    return false
  }
  return Boolean(
    file.currentActiveVersionNo ||
      file.publishedArtifactAvailable ||
      file.stampedArtifactAvailable ||
      supersededPredecessorVersions.value.length
  )
})
const publishCompletionSummaryItems = computed(() => {
  const file = fileDetail.value
  if (!file) {
    return []
  }
  if (publishCompletionSummaryMode.value === 'NATIVE') return buildNativePublishCompletionSummary(file)
  if (publishCompletionSummaryMode.value !== 'LEGACY') return []
  const activeVersionNo = String(file.currentActiveVersionNo || '').trim()
  const currentVersionNo = String(file.versionNo || '').trim()
  const masterPointsToCurrent = Boolean(
    file.status === 'ACTIVE' && (!activeVersionNo || activeVersionNo === currentVersionNo)
  )
  const predecessorText = supersededPredecessorVersions.value.length
    ? supersededPredecessorVersions.value.map(getVersionHistoryIdentityText).join('；')
    : '未发现被当前版本替换的旧版'
  const browserLanded = Boolean(
    file.publishedArtifactAvailable && file.stampedArtifactAvailable
  )
  return [
    {
      key: 'new-active',
      label: '新版 ACTIVE',
      value: `${getDccVersionDisplayText(currentVersionNo)} / ${getDetailStatusLabel(file.status)}`,
      description: '新版审批完成后已进入 ACTIVE 状态。',
      ok: file.status === 'ACTIVE'
    },
    {
      key: 'old-superseded',
      label: '旧版 SUPERSEDED',
      value: predecessorText,
      description: '旧版通过 supersededByFileId 指向当前生效版本。',
      ok: supersededPredecessorVersions.value.length > 0
    },
    {
      key: 'master-current',
      label: 'master 当前生效版本',
      value: activeVersionNo ? `已指向 ${getDccVersionDisplayText(activeVersionNo)}` : '详情未返回 master 当前版本号',
      description: 'master 当前生效版本应与当前详情版本一致。',
      ok: masterPointsToCurrent
    },
    {
      key: 'controlled-browser-landed',
      label: '受控浏览落位',
      value: `目录：${controlledBrowserDirectoryPath.value}；发布件：${file.publishedArtifactAvailable ? '可用' : '缺失'}（publishedFileId 状态）；盖章件：${file.stampedArtifactAvailable ? '可用' : '缺失'}（stampedFileId 状态）`,
      description: '受控浏览最终目录、发布文件和盖章文件已在详情页可追溯。',
      ok: browserLanded
    },
    {
      key: 'visibility-scope',
      label: '可见范围说明',
      value: publishVisibilityScopeText.value,
      description: '发布完成后按分类、目录、项目代码和 VIEW 权限矩阵决定可见人员。',
      ok: true
    }
  ]
})
const getPreviewApprovalProgress = (snapshot: ControlledFileRouteSnapshotVO) =>
  stageProgressList.value.find((item) => item.stageCode === snapshot.stageCode)

type ControlledFileDepartmentObligationDetail = {
  snapshotId?: number | null
  departmentId?: number | null
  departmentName?: string | null
  assigneeUserId?: number | null
  assigneeName?: string | null
  leaderConfigDigest?: string | null
  obligationId?: string | null
  bpmTaskId?: string | null
}

type ControlledFileRouteSnapshotDetail = ControlledFileRouteSnapshotVO & {
  candidateSourceNames?: Array<string | null>
  departmentObligations?: ControlledFileDepartmentObligationDetail[]
}

const asRouteSnapshotDetail = (snapshot: ControlledFileRouteSnapshotVO) =>
  snapshot as ControlledFileRouteSnapshotDetail

const formatDepartmentObligations = (snapshot: ControlledFileRouteSnapshotVO) =>
  (asRouteSnapshotDetail(snapshot).departmentObligations || [])
    .map((obligation) => obligation.departmentName || '部门名称未记录')
    .join('、') || '-'

const formatAssigneeSnapshots = (snapshot: ControlledFileRouteSnapshotVO) =>
  (asRouteSnapshotDetail(snapshot).departmentObligations || [])
    .map((obligation) => {
      const assigneeName =
        obligation.assigneeName ||
        '用户姓名未记录'
      return `${obligation.departmentName || '部门名称未记录'}：${assigneeName}`
    })
    .join('；') || '-'

const getRouteSnapshotCandidateText = (snapshot: ControlledFileRouteSnapshotVO) => {
  const candidateIds =
    snapshot.candidateSourceIds?.length || !snapshot.candidateSourceId
      ? snapshot.candidateSourceIds || []
      : [snapshot.candidateSourceId]
  if (snapshot.candidateSourceType === 'USER') {
    return resolveUserNames(candidateIds)
  }
  if (snapshot.candidateSourceType === 'POSITION') {
    return candidateIds.length
      ? `按 ${candidateIds.length} 个审批角色解析`
      : '按审批角色解析'
  }
  if (snapshot.candidateSourceType === 'DEPT') {
    const names = asRouteSnapshotDetail(snapshot).candidateSourceNames || []
    return names.map(name => name || '部门名称未记录').join('、') || '未返回会签部门'
  }
  return '按路线配置解析'
}

const routeSnapshotRows = computed(() =>
  [...(fileDetail.value?.routeSnapshots || [])]
    .sort(
      (left, right) =>
        (left.stageOrder ?? left.stageNo ?? 0) - (right.stageOrder ?? right.stageNo ?? 0)
    )
    .map((snapshot) => {
      const progress = getPreviewApprovalProgress(snapshot)
      const stageDisplayName =
        progress?.stageName ||
        resolveDccStageDisplayName(
          snapshot.stageCode,
          snapshot.stageName || snapshot.stageCode || `阶段 ${snapshot.stageNo || '-'}`
        )
      const approveRatioText =
        snapshot.approveRatio === undefined || snapshot.approveRatio === null
          ? '-'
          : `${snapshot.approveRatio}%`
      const approveMethodLabel = getOptionLabel(ROUTE_APPROVE_METHOD_OPTIONS, snapshot.approveMethod)
      const approvalProgressText = progress?.completionText || '-'
      const approvalHint = progress?.sameLayerHint || '-'
      const approvalStatusLabel = progress?.isCompleted
        ? '已完成'
        : progress?.isCurrent
          ? '当前阶段'
          : '待处理'
      return {
        ...snapshot,
        ...asRouteSnapshotDetail(snapshot),
        stageDisplayName,
        stageMetaText: `版本 ${snapshot.routeVersionNo || '-'} · 阶段 ${snapshot.stageNo || '-'} · ${
          snapshot.stageCode || '-'
        }`,
        candidateSourceLabel: getOptionLabel(ROUTE_CANDIDATE_SOURCE_OPTIONS, snapshot.candidateSourceType),
        candidateText: getRouteSnapshotCandidateText(snapshot),
        departmentObligationText: formatDepartmentObligations(snapshot),
        assigneeSnapshotText: formatAssigneeSnapshots(snapshot),
        approveMethodLabel,
        approveRatioText,
        approvalProgressText,
        approvalHint,
        approvalStatusLabel,
        approvalRequirementText: `${approvalStatusLabel} ${approveMethodLabel} ${approveRatioText} ${approvalProgressText} ${approvalHint}`,
        resolvedUserNames: resolveUserNames(snapshot.resolvedUserIds),
        approvalStatusTagType: progress?.isCompleted
          ? 'success'
          : progress?.isCurrent
            ? 'primary'
            : 'info'
      }
    })
)
const pagedRouteSnapshotRows = computed(() =>
  getPagedDetailRows(
    routeSnapshotRows.value,
    routeSnapshotListState.pageNo,
    routeSnapshotListState.pageSize
  )
)

const previewApprovalRows = computed(() =>
  [...(fileDetail.value?.routeSnapshots || [])]
    .sort(
      (left, right) =>
        (left.stageOrder ?? left.stageNo ?? 0) - (right.stageOrder ?? right.stageNo ?? 0)
    )
    .map((snapshot) => {
      const progress = getPreviewApprovalProgress(snapshot)
      const stageName = resolveDccStageDisplayName(
        snapshot.stageCode,
        snapshot.stageName || snapshot.stageCode || `阶段 ${snapshot.stageNo || '-'}`
      )
      return {
        ...snapshot,
        ...asRouteSnapshotDetail(snapshot),
        stageDisplayName: progress?.stageName || stageName,
        approveMethodLabel: getOptionLabel(ROUTE_APPROVE_METHOD_OPTIONS, snapshot.approveMethod),
        approveRatioText:
          snapshot.approveRatio === undefined || snapshot.approveRatio === null
            ? '-'
            : `${snapshot.approveRatio}%`,
        resolvedUserNames: resolveUserNames(snapshot.resolvedUserIds),
        departmentObligationText: formatDepartmentObligations(snapshot),
        assigneeSnapshotText: formatAssigneeSnapshots(snapshot),
        approvalProgressText: progress?.completionText || '-',
        approvalHint: progress?.sameLayerHint || '-',
        approvalStatusLabel: progress?.isCompleted
          ? '已完成'
          : progress?.isCurrent
            ? '当前阶段'
            : '待处理',
        approvalStatusTagType: progress?.isCompleted
          ? 'success'
          : progress?.isCurrent
            ? 'primary'
            : 'info'
      }
    })
)
const isReturnedApplicantTask = computed(
  () =>
    Boolean(approvalTodoTask.value?.id) &&
    fileStatus.value === 'PENDING_APPLICANT_REWORK' &&
    isCurrentFileRequester.value
)
const approvalActionLabels = computed(() => {
  const labels = getDccApprovalActionLabels(approvalTodoTask.value?.taskDefinitionKey)
  if (!isReturnedApplicantTask.value) {
    return labels
  }
  return {
    ...labels,
    approveText: '处理回退',
    dialogTitle: '申请人返工修改'
  }
})
const actionDialogTitle = computed(() => {
  if (approvalTodoTask.value?.taskDefinitionKey === 'MATRIX_APPROVAL') {
    return actionDialog.mode === 'reject' ? '会签批准驳回' : '会签批准通过'
  }
  if (canShowSignoffAssignment.value && actionDialog.mode === 'reject') return '部门负责人驳回'
  if (approvalTodoTask.value?.taskDefinitionKey === 'MATRIX_REVIEW') {
    return actionDialog.mode === 'reject' ? '会签驳回' : '会签通过'
  }
  if (approvalTodoTask.value?.taskDefinitionKey === 'SUPERVISOR_REVIEW') {
    return actionDialog.mode === 'reject' ? '所属部门主管审核驳回' : '所属部门主管审核通过'
  }
  return actionDialog.mode === 'reject' ? '驳回并签名' : '批准并签名'
})
const isFourthNodeApprovalTask = computed(
  () =>
    approvalTodoTask.value?.taskDefinitionKey === 'DOC_CONTROL_APPROVAL' ||
    fileStatus.value === 'PENDING_DOC_CONTROL_APPROVAL'
)
const isExternalReviewProcess = computed(
  () =>
    fileDetail.value?.processType === 'EXTERNAL_REVIEW' ||
    fileDetail.value?.processDefinitionKey === 'dcc-external-file-review'
)
const shouldCollectFourthNodeFiles = computed(
  () =>
    actionDialog.visible &&
    actionDialog.mode === 'approve' &&
    isFourthNodeApprovalTask.value &&
    !isExternalReviewProcess.value
)
const shouldCollectExternalReviewConclusion = computed(
  () =>
    actionDialog.visible &&
    actionDialog.mode === 'approve' &&
    isFourthNodeApprovalTask.value &&
    isExternalReviewProcess.value
)
const returnTargetOptions = computed(() => {
  const currentTaskDefinitionKey = approvalTodoTask.value?.taskDefinitionKey || currentStage.value?.stageCode
  if (currentTaskDefinitionKey === APPLICANT_REWORK_TASK_DEFINITION_KEY) {
    return []
  }
  const snapshots = [...(fileDetail.value?.routeSnapshots || [])]
    .filter((item) => item.stageCode)
    .sort(
      (left, right) =>
        (left.stageOrder ?? left.stageNo ?? 0) - (right.stageOrder ?? right.stageNo ?? 0)
    )
  const currentIndex = snapshots.findIndex((item) => item.stageCode === currentTaskDefinitionKey)
  const options = [
    {
      label: '申请人修改',
      value: APPLICANT_REWORK_TASK_DEFINITION_KEY
    }
  ]
  if (currentIndex > 0) {
    const target = snapshots[currentIndex - 1]
    if (target.stageCode) {
      options.push({
        label: resolveDccStageDisplayName(target.stageCode, target.stageName || target.stageCode),
        value: target.stageCode
      })
    }
  }
  return options
})
const taskActionDialogTitle = computed(() => {
  const titleMap: Record<DccTaskActionMode, string> = {
    return: '回退签名',
    transfer: '转办签名',
    sign: '加签签名'
  }
  return titleMap[taskActionDialog.mode]
})
const pendingTrainingAssignments = computed(() =>
  getPendingTrainingAssignments(fileDetail.value?.trainingStatuses, currentUserId.value)
)
const flattenedTrainingAssignments = computed(() =>
  flattenTrainingAssignments(fileDetail.value?.trainingStatuses)
)
const trainingCompletionSummary = computed(() =>
  getDetailTrainingCompletionSummary(flattenedTrainingAssignments.value, userNameMap.value)
)
const trainingStatusRows = computed(() =>
  flattenedTrainingAssignments.value.map((row) => {
    const summary = getDetailTrainingAssignmentSummary(row)
    return {
      ...row,
      departmentName: deptNameMap.value.get(row.departmentId) || '部门名称未记录',
      traineeName: getTrainingAssignmentUserSummary(row, userNameMap.value),
      trainingSummary: summary,
      trainingSummaryText: [
        summary.statusLabel,
        summary.progressText,
        summary.eligibilityLabel,
        `部门：${summary.departmentStatusLabel}`,
        `确认：${summary.acknowledgedAtText}`
      ].join(' ')
    }
  })
)
const pagedTrainingStatusRows = computed(() =>
  getPagedDetailRows(
    trainingStatusRows.value,
    trainingStatusListState.pageNo,
    trainingStatusListState.pageSize
  )
)
const manualReleasePermissionGapVisible = computed(
  () => fileStatus.value === 'PENDING_MANUAL_DISTRIBUTION' && !detailActionState.value.canManualRelease
)
const distributionReceiptRows = computed(() =>
  paperDistributionRecords.value
)
const isElectronicReceiptConfirmDisabled = computed(
  () => electronicReceiptDialog.submitting || electronicReceiptDialog.confirmCountdownSeconds > 0
)

const getControlledPrintStatusLabel = (status: string | undefined) => {
  const statusMap: Record<string, string> = {
    DIRECT_PRINTED: '已直接打印',
    APPROVED: '已审批',
    PENDING_APPROVAL: '待审批',
    REJECTED: '已驳回'
  }
  return status ? statusMap[status] || status : '-'
}

const buildControlledPrintCopyNumbers = (record?: ControlledFilePrintRecordVO | null) => {
  if (!record?.printNo) {
    return []
  }
  const copies = Math.max(1, Math.floor(Number(record.copies || 1)))
  const width = Math.max(2, String(copies).length)
  return Array.from({ length: copies }, (_, index) => `${record.printNo}-${String(index + 1).padStart(width, '0')}`)
}

const formatControlledPrintCopyNumberRange = (record?: ControlledFilePrintRecordVO | null) => {
  const copyNumbers = buildControlledPrintCopyNumbers(record)
  if (!copyNumbers.length) {
    return '-'
  }
  return copyNumbers.length === 1
    ? copyNumbers[0]
    : `${copyNumbers[0]} ~ ${copyNumbers[copyNumbers.length - 1]}`
}

const controlledPrintRecordRows = computed(() =>
  controlledPrintRecords.value.map((record) => ({
    ...record,
    copyNumbers: formatControlledPrintCopyNumberRange(record),
    printUserName: record.printUserName || userNameMap.value.get(record.printUserId) || '用户姓名未记录',
    approvalStatusText: getControlledPrintStatusLabel(record.approvalStatus)
  }))
)
const pagedControlledPrintRecordRows = computed(() =>
  getPagedDetailRows(
    controlledPrintRecordRows.value,
    controlledPrintRecordListState.pageNo,
    controlledPrintRecordListState.pageSize
  )
)

const formatControlledPrintCopyNumberList = (record?: ControlledFilePrintRecordVO | null) => {
  const copyNumbers = buildControlledPrintCopyNumbers(record)
  return copyNumbers.length ? copyNumbers.join('、') : '-'
}

const clearControlledPrintRecordHighlightTimer = () => {
  if (controlledPrintHighlightTimer) {
    clearTimeout(controlledPrintHighlightTimer)
    controlledPrintHighlightTimer = undefined
  }
}

const getControlledPrintRecordRowClassName = ({
  row
}: {
  row: ControlledFilePrintRecordVO
}) => (row.id === controlledPrintHighlightRecordId.value ? 'controlled-print-record-row--latest' : '')

const focusControlledPrintRecord = async (recordId: number | undefined, shouldScroll = true) => {
  if (!recordId) {
    return
  }
  latestControlledPrintRecordId.value = recordId
  controlledPrintHighlightRecordId.value = recordId
  clearControlledPrintRecordHighlightTimer()
  const recordIndex = controlledPrintRecordRows.value.findIndex((row) => row.id === recordId)
  if (recordIndex >= 0) {
    const safePageSize = Math.max(1, Number(controlledPrintRecordListState.pageSize) || 10)
    controlledPrintRecordListState.pageNo = Math.floor(recordIndex / safePageSize) + 1
  }
  await nextTick()
  if (shouldScroll) {
    const section = document.querySelector('[data-testid="dcc-controlled-print-records"]')
    section?.scrollIntoView({ behavior: 'smooth', block: 'start' })
    const marker = document.querySelector(`[data-controlled-print-record-id="${recordId}"]`)
    marker?.closest('tr')?.scrollIntoView({ behavior: 'smooth', block: 'center' })
  }
  controlledPrintHighlightTimer = setTimeout(() => {
    if (controlledPrintHighlightRecordId.value === recordId) {
      controlledPrintHighlightRecordId.value = undefined
    }
  }, 8000)
}

const handleViewLatestControlledPrintRecord = async () => {
  controlledPrintResultDialog.visible = false
  await focusControlledPrintRecord(latestControlledPrintRecordId.value, true)
}

const shouldLoadControlledPrintRecords = () =>
  Boolean(controlledFileId.value) &&
  !viewerMode.value &&
  showLifecycleTraceSections.value &&
  controlledPrintAllowed.value

const loadControlledPrintRecords = async () => {
  const sequence = detailLoadSequence, requestedId = controlledFileId.value, requestedRoute = route.fullPath
  const isCurrent = () => isCurrentDetailLoad(sequence, requestedId, requestedRoute)
  controlledPrintRecordsError.value = ''
  if (!shouldLoadControlledPrintRecords()) {
    controlledPrintRecords.value = []
    return
  }
  controlledPrintRecordsLoading.value = true
  try {
    const records = await getControlledFilePrintRecords(requestedId)
    if (isCurrent()) controlledPrintRecords.value = records
  } catch (error) {
    if (!isCurrent()) return
    controlledPrintRecords.value = []
    controlledPrintRecordsError.value = resolveReadSideErrorMessage(
      error,
      '受控打印记录加载失败，请查看后端错误后重试。'
    )
  } finally {
    if (isCurrent()) controlledPrintRecordsLoading.value = false
  }
}



const buildPublishBusinessActionContext = (
  detail: ControlledFileVO | undefined,
  reason = '发布候选版本'
): BusinessActionContextVO | null => {
  if (!detail?.id || !detail.versionNo || !detail.status) {
    return null
  }
  return {
    dataDomain: 'DCC',
    systemCode: 'DCC',
    objectType: 'CONTROLLED_FILE',
    objectId: String(detail.id),
    objectVersion: detail.versionNo,
    actionCode: DCC_PUBLISH_ACTION_CODE,
    objectState: detail.status,
    orgCode: '',
    deptCode: String(userStore.getUser.deptId || ''),
    roleCodes: userStore.getRoles,
    productCode: detail.productCode || '',
    categoryCode: detail.categoryId ? String(detail.categoryId) : '',
    reason
  }
}

const loadActiveObsoleteAction = async (
  detail: ControlledFileVO,
  sequence = detailLoadSequence,
  requestedId = controlledFileId.value,
  requestedRoute = route.fullPath
) => {
  if (!isCurrentDetailLoad(sequence, requestedId, requestedRoute)) return
  activeObsoleteAction.value = null
  activeObsoleteActionError.value = ''
  if (!applicationViewMode.value && (viewerMode.value || !showDetailManagementActions.value)) {
    return
  }
  if (!['ACTIVE', 'CONTROLLED_PENDING_EFFECTIVE'].includes(detail.status)) {
    return
  }
  if (detail.canObsolete !== true) return
  // The file projection already proves whether an obsolete request exists.
  if (detail.actionProjection?.actionLockReason !== 'OBSOLETE_APPROVAL_PENDING'
    || !detail.actionProjection.pendingRequestId) return
  const action = detail.actionProjection.activeObsoleteAction
  if (!action || String(action.id) !== String(detail.actionProjection.pendingRequestId)) {
    activeObsoleteActionError.value = '当前作废申请状态不完整，请刷新后重试。'
    return
  }
  activeObsoleteAction.value = action
}

const loadActivePublishAction = async (
  detail: ControlledFileVO,
  sequence = detailLoadSequence,
  requestedId = controlledFileId.value,
  requestedRoute = route.fullPath
) => {
  if (!isCurrentDetailLoad(sequence, requestedId, requestedRoute)) return
  activePublishAction.value = null
  activePublishActionError.value = ''
  if (viewerMode.value || !showDetailManagementActions.value) {
    return
  }
  if (detail.status !== 'READY_TO_PUBLISH') {
    return
  }
  const context = buildPublishBusinessActionContext(detail)
  if (!context) {
    activePublishActionError.value = '当前候选版本缺少平台动作上下文，发布入口已锁定。'
    return
  }
  try {
    const action = await findActiveBusinessAction(context)
    if (isCurrentDetailLoad(sequence, requestedId, requestedRoute)) activePublishAction.value = action
  } catch (error) {
    if (isCurrentDetailLoad(sequence, requestedId, requestedRoute)) {
      activePublishActionError.value = resolveReadSideErrorMessage(error, '发布动作状态加载失败，请查看后端错误后重试。')
    }
  }
}

let detailLoadSequence = 0
const readDetailAuthority = () => JSON.stringify([String(currentUserId.value), String(getTenantId() ?? ''), String(getVisitTenantId() ?? '')])
let detailLoadAuthority = ''
const workingBrowserLoadedContext = ref<{ sequence: number; fileId: string; route: string }>()
const isWorkingBrowserDetailCurrent = computed(() => Boolean(workingBrowserLoadedContext.value
  && workingBrowserLoadedContext.value.sequence === detailLoadSequence
  && workingBrowserLoadedContext.value.fileId === controlledFileId.value
  && workingBrowserLoadedContext.value.route === route.fullPath
  && String(fileDetail.value?.id) === controlledFileId.value))

const selectedRelationApplication = ref<DetailRelationApplicationSelection | null>(null)
const relationApplicationSelectionError = ref('')
const hasRelationApplicationContext = computed(() => Boolean(fileDetail.value?.processInstanceId
  || detailReadSelectionState.value.selection?.bpmRound || detailReadSelectionState.value.selection?.taskId))
const relationApplicationContextKey = computed(() => JSON.stringify([
  applicationRoundContextKey.value, workingBrowserLoadedContext.value?.sequence
]))
const relationApplicationSelection = computed(() => !isWorkingBrowserDetailCurrent.value ? null
  : hasRelationApplicationContext.value ? selectedRelationApplication.value : undefined)
const onApplicationSelectionChange = computed(() => {
  const context = relationApplicationContextKey.value, file = fileDetail.value
  return (selection: DetailRelationApplicationSelection | null) => {
    if (context !== relationApplicationContextKey.value || file !== fileDetail.value
      || !isWorkingBrowserDetailCurrent.value || !hasRelationApplicationContext.value) return
    selectedRelationApplication.value = null
    relationApplicationSelectionError.value = ''
    if (!selection || !file) return
    try {
      assertRelationApplicationSelection(file, selection)
      const round = applicationRoundSelection.value
      if (round.blockedReason || (round.lockPrimaryRound && selection.bpmRound !== round.primaryBpmRound))
        throw new Error(round.blockedReason || '所选关联申请不属于当前核验的办理轮次')
      if (round.lockPrimaryRound && detailReadSelectionState.value.selection?.applicationType
        && selection.applicationType !== detailReadSelectionState.value.selection.applicationType)
        throw new Error('所选关联申请类型与详情来源不一致')
      selectedRelationApplication.value = { ...selection }
    } catch (error) {
      relationApplicationSelectionError.value = error instanceof Error ? error.message : String(error)
    }
  }
})
const stopRelationApplicationContext = watch(
  [relationApplicationContextKey, () => fileDetail.value, isWorkingBrowserDetailCurrent],
  () => { selectedRelationApplication.value = null; relationApplicationSelectionError.value = '' },
  { flush: 'sync' }
)

const isActiveControlledFileDetailRoute = (fileId: string, fullPath: string) =>
  /^[1-9][0-9]*$/.test(fileId) && BigInt(fileId) <= 9223372036854775807n &&
  typeof route.params.id === 'string' && route.params.id === fileId &&
  route.path === `/dcc/controlled-file/detail/${fileId}` && route.fullPath === fullPath

const isCurrentDetailLoad = (sequence: number, requestedId: string, requestedRoute: string) =>
  isActiveControlledFileDetailRoute(requestedId, requestedRoute) &&
  sequence === detailLoadSequence &&
  requestedId === controlledFileId.value &&
  requestedRoute === route.fullPath &&
  detailLoadAuthority === readDetailAuthority()

const loadData = async (sequence: number, requestedId: string, requestedRoute: string) => {
  if (!isCurrentDetailLoad(sequence, requestedId, requestedRoute)) return false
  const selectedRead = resolveDetailReadSelection(requestedId, route.query || {})
  const canReadControlledFileAuxiliaries = checkPermi(['dcc:controlled-file:query'])
  const [
    detail,
    categoryList,
    users,
    departments,
    paperRecords,
    approvalPrintTemplate
  ] = await Promise.all([
    getControlledFile(requestedId, selectedRead.bodyReadContext
      ? { bodyReadContext: selectedRead.bodyReadContext }
      : { bpmRound: selectedRead.bpmRound, taskId: selectedRead.taskId, applicationType: selectedRead.applicationType }),
    canReadControlledFileAuxiliaries ? getFileCategoryList() : Promise.resolve([]),
    canReadControlledFileAuxiliaries ? getSimpleUserList() : Promise.resolve([]),
    canReadControlledFileAuxiliaries ? getSimpleDeptList() : Promise.resolve([]),
    viewerMode.value || !showLifecycleTraceSections.value || !canReadControlledFileAuxiliaries
      ? Promise.resolve([])
      : getPaperDistributionRecords(requestedId),
    viewerMode.value || !showLifecycleTraceSections.value || !canReadControlledFileAuxiliaries
      ? Promise.resolve(null)
      : getActiveApprovalPrintTemplate()
  ])
  if (!isCurrentDetailLoad(sequence, requestedId, requestedRoute)) {
    return false
  }
  if (String(detail?.id) !== requestedId) throw new Error('文件详情响应与当前所选文件身份不一致，请重新读取')
  if (selectedRead.expectedVersionNo && selectedRead.expectedVersionNo !== detail.versionNo)
    throw new Error('详情响应与来源指定的原始版本不一致')
  fileDetail.value = detail
  if (selectedRead.bpmRound && !selectedRead.taskId) applicationApprovalRead.value = {
    contextKey: applicationRoundContextKey.value, processInstanceId: selectedRead.bpmRound, taskId: selectedRead.taskId || ''
  }
  workingBrowserLoadedContext.value = { sequence, fileId: requestedId, route: requestedRoute }
  await loadActiveObsoleteAction(detail, sequence, requestedId, requestedRoute)
  if (!isCurrentDetailLoad(sequence, requestedId, requestedRoute)) return false
  if (!isCurrentDetailLoad(sequence, requestedId, requestedRoute)) return false
  await loadActivePublishAction(detail, sequence, requestedId, requestedRoute)
  if (!isCurrentDetailLoad(sequence, requestedId, requestedRoute)) return false
  fileAccessExplanation.value = detail.accessExplanation || null
  categories.value = categoryList
  // 详情使用文件的 directoryPath；全量目录树仅在修改基础信息时读取。
  directories.value = []
  activeApprovalPrintTemplate.value = approvalPrintTemplate
  paperDistributionRecords.value = paperRecords || []
  await loadControlledPrintRecords()
  if (!isCurrentDetailLoad(sequence, requestedId, requestedRoute)) return false
  categoryNameMap.value = new Map(categoryList.map((item) => [item.id as number, item.name]))
  directoryNameMap.value = new Map()
  directoryPathMap.value = new Map()
  userNameMap.value = new Map(
    users.map((item: UserVO) => {
      const displayName = getControlledDetailPersonText(buildDetailUserDisplayName(item))
      return [item.id, displayName === '-' ? '用户姓名未记录' : displayName]
    })
  )
  approvalUserNameMap.value = new Map(
    users.map((item: UserVO) => [item.id, item.nickname || item.username || ''])
  )
  departmentList.value = departments
  deptNameMap.value = new Map(departments.map((item: DeptVO) => [item.id as number, item.name]))
  return true
}

const loadDccSignatureEvidenceList = async () => {
  const requestSequence = ++dccSignatureEvidenceRequestSequence
  const requestedFileId = String(controlledFileId.value || '').trim()
  const requestedRoute = route.fullPath
  const requestedPageNo = dccSignatureEvidenceQueryParams.pageNo
  const requestedPageSize = dccSignatureEvidenceQueryParams.pageSize
  const requestedDetailSequence = detailLoadSequence
  const requestedAuthority = readDetailAuthority()
  const isCurrentRequest = () =>
    requestSequence === dccSignatureEvidenceRequestSequence &&
    requestedFileId === String(controlledFileId.value || '').trim() &&
    requestedRoute === route.fullPath &&
    requestedPageNo === dccSignatureEvidenceQueryParams.pageNo &&
    requestedPageSize === dccSignatureEvidenceQueryParams.pageSize &&
    requestedDetailSequence === detailLoadSequence && requestedAuthority === readDetailAuthority()

  dccSignatureEvidenceError.value = ''
  if (viewerMode.value || !showSignatureTraceSections.value) {
    if (!isCurrentRequest()) return
    dccSignatureEvidenceList.value = []
    dccSignatureEvidenceTotal.value = 0
    return
  }
  if (!requestedFileId) {
    if (!isCurrentRequest()) return
    dccSignatureEvidenceList.value = []
    dccSignatureEvidenceTotal.value = 0
    return
  }
  if (!checkPermi(['dcc:controlled-file:signature:manage'])) {
    if (!isCurrentRequest()) return
    dccSignatureEvidenceError.value =
      '当前可查看签核追溯摘要；高级签名留痕需 DCC 电子签名管理权限。'
    dccSignatureEvidenceList.value = []
    dccSignatureEvidenceTotal.value = 0
    return
  }
  if (!isCurrentRequest()) return
  dccSignatureEvidenceLoading.value = true
  try {
    const data = await getDccElectronicSignaturePage({
      controlledFileId: requestedFileId,
      pageNo: requestedPageNo,
      pageSize: requestedPageSize
    })
    if (!isCurrentRequest()) return
    dccSignatureEvidenceList.value = data.list || []
    dccSignatureEvidenceTotal.value = data.total || 0
  } catch (error) {
    if (!isCurrentRequest()) return
    dccSignatureEvidenceList.value = []
    dccSignatureEvidenceTotal.value = 0
    dccSignatureEvidenceError.value = resolveReadSideErrorMessage(
      error,
      '签名留痕加载失败；审批任务加载不受影响，请根据后端错误提示修正权限后重试。'
    )
  } finally {
    if (isCurrentRequest()) {
      dccSignatureEvidenceLoading.value = false
    }
  }
}

const loadAccessExplanationOnly = async (
  sequence = detailLoadSequence,
  requestedId = controlledFileId.value,
  requestedRoute = route.fullPath
) => {
  if (!isCurrentDetailLoad(sequence, requestedId, requestedRoute)) return
  try {
    const explanation = await getControlledFileAccessExplanation(requestedId)
    if (!isCurrentDetailLoad(sequence, requestedId, requestedRoute)) return
    fileAccessExplanation.value = explanation
    accessExplanationError.value = ''
  } catch (error) {
    if (!isCurrentDetailLoad(sequence, requestedId, requestedRoute)) return
    fileAccessExplanation.value = null
    accessExplanationError.value = resolveReadSideErrorMessage(
      error,
      '权限说明加载失败，请根据后端错误提示修正后重试。'
    )
  }
}

const findCurrentUserTodoTask = (taskList: DccTaskLike[]) => {
  const userId = toExactUserId(currentUserId.value)
  if (userId === undefined) {
    return null
  }
  return (
    taskList.find((task) => {
      const requestedTaskId = detailReadSelectionState.value.selection?.taskId || ''
      if (task.processInstanceId !== approvalProcessInstanceId.value
        || (requestedTaskId && String(task.id) !== requestedTaskId)) return false
      const taskAssigneeId = toExactUserId(task.assigneeUser?.id)
      const taskAssigneeUserId = toExactUserId(task.assigneeUserId)
      const taskAssignee = toExactUserId(task.assignee)
      return (
        (taskAssigneeId === userId || taskAssigneeUserId === userId || taskAssignee === userId) &&
        (task.status === DCC_BPM_TASK_STATUS.RUNNING ||
          task.status === DCC_BPM_TASK_STATUS.APPROVING)
      )
    }) || null
  )
}

const syncStageProgress = () => {
  const scope = approvalProgressScope.value
  if (!scope) { stageProgressList.value = []; return }
  if (scope.applicationType !== 'LEGACY' && scope.applicationType !== 'EXTERNAL_REVIEW') {
    const unavailable = getNativeApprovalFlowUnavailableReason(scope)
    if (unavailable) {
      stageProgressList.value = []
      approvalProgressError.value = unavailable
      return
    }
    approvalProgressError.value = ''
    stageProgressList.value = buildNativeApprovalProgress(scope, {
      fileId: String(fileDetail.value?.id || ''), fileBpmRound: fileDetail.value?.processInstanceId,
      needTraining: fileDetail.value?.needTraining,
      effectiveMode: fileDetail.value?.effectiveMode,
      status: fileDetail.value?.status, controlledTime: fileDetail.value?.controlledTime, distributedTime: fileDetail.value?.distributedTime,
      activatedTime: fileDetail.value?.activatedTime,
      trainingRecordAvailable: fileDetail.value?.trainingRecordAvailable,
      signoffAssignment: signoffAssignmentState.value?.fileId === String(fileDetail.value?.id || '')
        && signoffAssignmentState.value.taskId === String(approvalTodoTask.value?.id || '')
        && typeof signoffAssignmentState.value.assigned === 'boolean'
        && approvalTodoTask.value?.processInstanceId === scope.bpmRound
        ? { taskId: signoffAssignmentState.value.taskId, assigned: signoffAssignmentState.value.assigned } : undefined
    }, approvalTaskList.value)
    return
  }
  stageProgressList.value = buildDccTaskStageProgress({
    routeSnapshots: fileDetail.value?.routeSnapshots,
    taskList: approvalTaskList.value,
    fileStatus: fileStatus.value
  })
}

const handleSignoffAssignmentState = (state: { fileId: string; taskId: string; assigned: boolean | undefined }) => {
  signoffAssignmentState.value = state
  syncStageProgress()
}

const loadApprovalDetail = async (sequence = detailLoadSequence, requestedId = controlledFileId.value,
                                  requestedRoute = route.fullPath) => {
  if (!isCurrentDetailLoad(sequence, requestedId, requestedRoute)) return
  const roundContextKey = applicationRoundContextKey.value
  applicationApprovalRead.value = undefined
  approvalProgressScope.value = undefined
  approvalProgressError.value = ''
  approvalProgressNotice.value = ''
  const selectedRead = resolveDetailReadSelection(requestedId, route.query)
  const processInstanceId = selectedRead.bpmRound || fileDetail.value?.processInstanceId || ''
  const taskId = selectedRead.taskId || ''
  const formalRead = !taskId && ['ACTIVE', 'CONTROLLED_PENDING_EFFECTIVE', 'SUPERSEDED', 'OBSOLETE'].includes(fileDetail.value?.status || '')
  const trainingProgressRead = !taskId && (canUploadApplicantTrainingRecord.value
    || fileDetail.value?.canReadTrainingApplicationProgress === true)
  if (viewerMode.value || isBrowserTraceabilityPage.value || (formalRead && !trainingProgressRead)) {
    if (selectedRead.bpmRound) applicationApprovalRead.value = {
      contextKey: roundContextKey, processInstanceId: selectedRead.bpmRound, taskId
    }
    approvalTodoTask.value = null
    approvalTaskList.value = []
    approvalLoading.value = false
    syncStageProgress()
    return
  }
  if ((isBrowserTraceabilityPage.value && !checkPermi(['bpm:task:query'])) || !processInstanceId) {
    approvalTodoTask.value = null
    approvalTaskList.value = []
    syncStageProgress()
    return
  }
  if (!taskId && !trainingProgressRead && !checkPermi(['bpm:task:query'])) {
    if (selectedRead.bpmRound) applicationApprovalRead.value = {
      contextKey: roundContextKey, processInstanceId: selectedRead.bpmRound, taskId
    }
    approvalProgressNotice.value = '当前可查阅本轮申请及已发生的审批记录；实时任务进度不在当前权限范围。'
    approvalTodoTask.value = null
    approvalTaskList.value = []
    approvalLoading.value = false
    syncStageProgress()
    return
  }
  const canLoadApprovalDetail = Boolean(taskId) || checkPermi(['bpm:process-instance:query'])
  approvalLoading.value = true
  try {
    if (trainingProgressRead) {
      const progress = await getControlledFileApplicationProgress(requestedId, processInstanceId)
      if (!isCurrentDetailLoad(sequence, requestedId, requestedRoute)) return
      const verified = validateApplicationApprovalRead(processInstanceId, '', progress.tasks)
      approvalProgressScope.value = resolveApprovalProgressScope({ fileId: requestedId, bpmRound: processInstanceId,
        nativeBpmRound: fileDetail.value?.processInstanceId, rounds: [progress] })
      approvalTaskList.value = progress.tasks
      approvalTodoTask.value = null
      applicationApprovalRead.value = { contextKey: roundContextKey, ...verified }
      syncStageProgress()
      return
    }
    const [taskList, detail] = await Promise.all([
      TaskApi.getTaskListByProcessInstanceId(processInstanceId),
      canLoadApprovalDetail
        ? ProcessInstanceApi.getApprovalDetail({ processInstanceId, taskId })
        : Promise.resolve(null)
    ])
    if (!isCurrentDetailLoad(sequence, requestedId, requestedRoute)) {
      return
    }
    const hasRequestedRoundContext = selectedRead.lockRound
    const verifiedRound = hasRequestedRoundContext ? validateApplicationApprovalRead(processInstanceId, taskId, taskList) : undefined
    if (detail?.todoTask) validateApplicationApprovalRead(processInstanceId, String(detail.todoTask.id), [detail.todoTask])
    validateApplicationApprovalRead(processInstanceId, taskId, taskList)
    const applicationReadContext = selectedRead.bodyReadContext || (selectedRead.lockRound && detail
      ? resolveDccApprovalBodyReadContext(detail.processInstance, detail.processDefinition?.key,
        fileDetail.value!, taskId || undefined, detail.todoTask) : undefined)
    if (selectedRead.lockRound && (!applicationReadContext || !('bpmRound' in applicationReadContext)
      || applicationReadContext.bpmRound !== processInstanceId
      || (selectedRead.applicationType && applicationReadContext.applicationType !== selectedRead.applicationType)))
      throw new Error('实际办理轮次缺少已核验的正式正文申请身份')
    const rounds = validateApplicationRoundMappings(requestedId, await getControlledFileApplicationRounds(requestedId,
      applicationReadContext ? serializeDccBodyReadContext(requestedId, applicationReadContext) : undefined))
    if (!isCurrentDetailLoad(sequence, requestedId, requestedRoute)) return
    const scope = resolveApprovalProgressScope({ fileId: requestedId, bpmRound: processInstanceId,
      nativeBpmRound: fileDetail.value?.processInstanceId, rounds, approvalDetail: detail })
    if (applicationReadContext && 'applicationType' in applicationReadContext
      && scope.applicationType !== applicationReadContext.applicationType)
      throw new Error('正式申请映射与已核验的办理申请类型不一致')
    approvalProgressScope.value = scope
    const normalizedTaskList = taskList as DccTaskLike[]
    approvalTaskList.value = normalizedTaskList
    approvalTodoTask.value = findCurrentUserTodoTask(normalizedTaskList)
    if (verifiedRound) applicationApprovalRead.value = { contextKey: roundContextKey, ...verifiedRound }
    syncStageProgress()
  } catch (cause) {
    if (isCurrentDetailLoad(sequence, requestedId, requestedRoute)) {
      approvalProgressScope.value = undefined
      approvalProgressError.value = resolveReadSideErrorMessage(cause, '无法确认当前申请的审批进度，请刷新后核对。')
      stageProgressList.value = []
    }
    if (isCurrentDetailLoad(sequence, requestedId, requestedRoute)) applicationApprovalRead.value = {
      contextKey: roundContextKey,
      error: resolveReadSideErrorMessage(cause, '实际办理轮次核验失败，未读取其他轮次属性')
    }
    throw cause
  } finally {
    if (isCurrentDetailLoad(sequence, requestedId, requestedRoute)) approvalLoading.value = false
  }
}

const reloadAll = async () => {
  if (distributionReadMode.value) {
    detailLoadSequence++
    fileDetail.value = undefined
    workingBrowserLoadedContext.value = undefined
    return
  }
  const sequence = ++detailLoadSequence
  detailLoadAuthority = readDetailAuthority()
  fileDetail.value = undefined
  fileAccessExplanation.value = null
  paperDistributionRecords.value = []
  approvalTodoTask.value = null
  approvalTaskList.value = []
  stageProgressList.value = []
  controlledPrintRecords.value = []
  controlledPrintRecordsLoading.value = false
  controlledPrintRecordsError.value = ''
  dccSignatureEvidenceRequestSequence++
  dccSignatureEvidenceList.value = []
  dccSignatureEvidenceTotal.value = 0
  dccSignatureEvidenceLoading.value = false
  dccSignatureEvidenceError.value = ''
  workingBrowserLoadedContext.value = undefined
  applicationApprovalRead.value = undefined
  approvalProgressScope.value = undefined
  approvalProgressError.value = ''
  approvalProgressNotice.value = ''
  const requestedId = controlledFileId.value
  const requestedRoute = route.fullPath
  if (!isActiveControlledFileDetailRoute(requestedId, requestedRoute)) {
    dccSignatureEvidenceRequestSequence++
    fileDetail.value = undefined
    fileAccessExplanation.value = null
    accessExplanationError.value = ''
    paperDistributionRecords.value = []
    approvalTodoTask.value = null
    approvalTaskList.value = []
    stageProgressList.value = []
    approvalLoading.value = false
    dccSignatureEvidenceList.value = []
    dccSignatureEvidenceTotal.value = 0
    dccSignatureEvidenceLoading.value = false
    dccSignatureEvidenceError.value = ''
    controlledPrintRecords.value = []
    controlledPrintRecordsLoading.value = false
    controlledPrintRecordsError.value = ''
    return
  }
  try {
    accessExplanationError.value = ''
    if (!await loadData(sequence, requestedId, requestedRoute)) {
      return
    }
    await loadDccSignatureEvidenceList()
    await loadApprovalDetail(sequence, requestedId, requestedRoute)
    if (!isCurrentDetailLoad(sequence, requestedId, requestedRoute)) {
      return
    }
    await openControlledPrintDialogFromRoute()
  } catch (error) {
    await loadAccessExplanationOnly(sequence, requestedId, requestedRoute)
    if (!isCurrentDetailLoad(sequence, requestedId, requestedRoute)) return
    const errorMessage = resolveReadSideErrorMessage(error, '受控文件详情加载失败，请查看权限说明后重试。')
    accessExplanationError.value = accessExplanationError.value ? `${errorMessage}；${accessExplanationError.value}` : errorMessage
    message.error(accessExplanationError.value)
  }
}

const formatDownloadDeniedReason = (reason?: string) => {
  const reasonLabels: Record<string, string> = {
    CATEGORY_DOWNLOAD_DENIED: '当前账号未获此文件分类的下载权限',
    DIRECTORY_DOWNLOAD_DENIED: '当前账号未获此目录的下载权限',
    PUBLISHED_FILE_MISSING: '发布文件尚未生成，暂不可下载',
    STATUS_NOT_ACTIVE: '当前查看版本尚未启用，暂不可下载'
  }
  if (!reason) return '当前权限不可下载'
  return reasonLabels[reason] || (/[\u4e00-\u9fff]/.test(reason) ? reason : '当前权限不可下载，请联系文控确认')
}
const formatAccessExplanation = (source?: string, reason?: string) => {
  if (!source && !reason) {
    return '-'
  }
  const sourceLabelMap: Record<string, string> = {
    CURRENT_VIEW_MATRIX: '当前查看矩阵',
    CURRENT_REVIEW_MATRIX: '当前审阅矩阵',
    ROUTE_SNAPSHOT: 'route snapshot',
    REQUESTER_SELF: '申请人自查',
    DIRECTORY_ADMIN: '目录管理员',
    DOWNLOAD_POLICY: '下载策略',
    DENIED: '拒绝'
  }
  const sourceLabel = source ? sourceLabelMap[source] || source : '-'
  return reason ? `${sourceLabel}：${reason}` : sourceLabel
}

const resolveUserNames = (userIds: number[]) => {
  if (!userIds || userIds.length === 0) {
    return '-'
  }
  return userIds.map((item) => userNameMap.value.get(item) || '用户姓名未记录').join('、')
}



const ensureCurrentDetailContext = () => {
  if (String(fileDetail.value?.id || '') === controlledFileId.value
    && isCurrentDetailLoad(detailLoadSequence, controlledFileId.value, route.fullPath)) return true
  message.warning('当前详情的身份或版本上下文已变化，请重新读取后重试。')
  return false
}
const ensureDetailActionAllowed = (action: Parameters<typeof isDccControlledFileActionAllowed>[1], actionLabel: string) => {
  if (!ensureCurrentDetailContext()) return false
  if (isDccControlledFileActionAllowed(fileDetail.value, action)) {
    return true
  }
  message.warning(`后端动作投影未放行${actionLabel}，请刷新后重试。`)
  return false
}

const openPreview = () => {
  if (!ensureDetailActionAllowed('PREVIEW', '预览受控文件')) {
    return
  }
  const context = resolveDetailBodyReadContext()
  window.open(buildControlledFileViewerPath(controlledFileId.value, 'detail', route.fullPath,
    serializeDccBodyReadContext(controlledFileId.value, context)), '_blank')
}

const resolveDetailBodyReadContext = (): DccBodyReadContext => {
  const file = fileDetail.value
  if (!file || String(file.id) !== controlledFileId.value) throw new Error('正文所选版本尚未读取或与当前文件不一致')
  if (Object.prototype.hasOwnProperty.call(route.query, 'bodyReadContext')) {
    const context = readDccBodyReadContextRoute(controlledFileId.value, route.query)
    if (context.intent !== 'DAILY' && context.expectedVersionNo !== file.versionNo) throw new Error('正文上下文版本与所选原始版本不一致')
    return context
  }
  const scope = approvalProgressScope.value
  const type = scope && scope.fileId === controlledFileId.value && scope.applicationType !== 'LEGACY'
    ? scope.applicationType : file.changeType === 'NEW' ? 'UPLOAD' : file.changeType === 'REVISION' ? 'REVISION' : undefined
  const requestTask = route.query.taskId
  const requestRound = route.query.processInstanceId
  // A live training owner is not an approval-history participant; PREVIEW still comes from the backend.
  if (!viewerMode.value && requestTask === undefined && file.status === 'PENDING_APPLICANT_TRAINING_RECORD'
    && file.canReadTrainingApplicationProgress === true && file.fileOwnerSignatureId
    && String(file.fileOwnerUserId) === String(currentUserId.value)
    && file.fileOwnerProcessInstanceId === file.processInstanceId
    && scope?.fileId === controlledFileId.value && scope.bpmRound === file.processInstanceId
    && (scope.applicationType === 'UPLOAD' || scope.applicationType === 'REVISION')
    && (requestRound === undefined || requestRound === scope.bpmRound)
    && isDccControlledFileActionAllowed(file, 'PREVIEW')) {
    return normalizeDccBodyReadContext(controlledFileId.value, { intent: 'TRAINING_APPLICATION',
      controlledFileId: controlledFileId.value, expectedVersionNo: file.versionNo,
      applicationType: scope.applicationType, bpmRound: scope.bpmRound })
  }
  if (requestTask !== undefined || requestRound !== undefined) {
    if (typeof requestRound !== 'string' || !scope || scope.fileId !== controlledFileId.value || scope.bpmRound !== requestRound)
      throw new Error('正文任务或历史轮次尚未通过正式申请身份核验')
    const task = approvalTodoTask.value
    return normalizeDccBodyReadContext(controlledFileId.value, {
      intent: task && String(task.id) === requestTask && task.processInstanceId === requestRound ? 'APPROVAL_TASK' : 'APPROVAL_HISTORY',
      controlledFileId: controlledFileId.value, expectedVersionNo: file.versionNo, applicationType: type, bpmRound: requestRound,
      ...(requestTask !== undefined ? { taskId: requestTask } : {})
    })
  }
  if (file.importSource === 'CONTROLLED_IMPORT' && file.status === 'CONTROLLED_PENDING_EFFECTIVE') {
    return normalizeDccBodyReadContext(controlledFileId.value, { intent: 'VERSION_HISTORY',
      controlledFileId: controlledFileId.value, expectedVersionNo: file.versionNo })
  }
  if (!viewerMode.value && canUploadApplicantTrainingRecord.value) {
    if (!scope || scope.fileId !== controlledFileId.value || scope.bpmRound !== file.processInstanceId)
      throw new Error('培训正文缺少精确本次申请轮次')
    return normalizeDccBodyReadContext(controlledFileId.value, { intent: 'TRAINING_APPLICATION', controlledFileId: controlledFileId.value,
      expectedVersionNo: file.versionNo, applicationType: type, bpmRound: scope.bpmRound })
  }
  if (!viewerMode.value && route.query.management === '1' && ['WORKING', 'REJECTED', 'PENDING_APPLICANT_REWORK'].includes(file.status)) {
    return normalizeDccBodyReadContext(controlledFileId.value, { intent: 'AUTHORING', controlledFileId: controlledFileId.value,
      expectedVersionNo: file.versionNo, ...(file.processInstanceId ? { applicationType: type, bpmRound: file.processInstanceId } : {}) })
  }
  return normalizeDccBodyReadContext(controlledFileId.value)
}

const detailBodyPreviewState = computed(() => {
  if (!fileDetail.value || !isWorkingBrowserDetailCurrent.value) return { source: undefined, error: '' }
  try {
    const context = resolveDetailBodyReadContext()
    return { source: buildDccControlledFilePreviewSource(controlledFileId.value, context), context, error: '' }
  }
  catch (error) { return { source: undefined, error: error instanceof Error ? error.message : String(error) } }
})



const openMetadataDialog = async () => {
  if (!canEditMetadata.value) {
    message.warning('后端动作投影未放行基础信息修改，请刷新后重试。')
    return
  }
  const sequence = detailLoadSequence
  const requestedId = controlledFileId.value
  const requestedRoute = route.fullPath
  try {
    const directoryTree = await getDirectoryTree()
    if (!isCurrentDetailLoad(sequence, requestedId, requestedRoute) || !canEditMetadata.value) return
    directories.value = directoryTree
    directoryNameMap.value = new Map(flattenTree(directoryTree).map(item => [item.id as number, item.name]))
    directoryPathMap.value = new Map(flattenTree(directoryTree).map(item => [item.id as number, item.directoryPath || item.name]))
    metadataDialogVisible.value = true
  } catch (error) {
    if (isCurrentDetailLoad(sequence, requestedId, requestedRoute)) {
      message.error(resolveReadSideErrorMessage(error, '目录读取失败，无法修改基础信息。'))
    }
  }
}

const handleRecognizeProjectCode = async () => {
  if (!fileDetail.value?.id || projectCodeRecognitionLoading.value) {
    return
  }
  projectCodeRecognitionLoading.value = true
  try {
    const result = await recognizeControlledFileProjectCode(fileDetail.value.id)
    if (result.recognitionStatus === 'UNKNOWN_DCC' || result.recognitionStatus === 'NO_MATCH') {
      message.success('识别完成，未知基础数据，请人工确认')
    } else if (result.recognitionStatus === 'NAME_MISMATCH') {
      message.success('识别完成，未识别项目名称，请人工确认')
    } else {
      message.success(`已识别基础信息：${result.projectName || '-'} / ${result.projectCode || '-'}`)
    }
    await reloadAll()
  } catch (error) {
    message.error(resolveReadSideErrorMessage(error, '基础信息识别失败，请查看错误提示后重试。'))
  } finally {
    projectCodeRecognitionLoading.value = false
  }
}

const openDccProjectCode = (projectCodeId: number) => {
  if (!fileDetail.value?.id) {
    router.push({
      path: '/mdm/project-code',
      query: { projectCodeId: String(projectCodeId) }
    })
    return
  }
  router.push({
    path: '/mdm/project-code',
    query: {
      projectCodeId: String(projectCodeId),
      associatedFocus: '1',
      associatedFileId: String(fileDetail.value.id),
      fileTypeTaxonomyId: fileDetail.value.fileTypeTaxonomyId
        ? String(fileDetail.value.fileTypeTaxonomyId)
        : undefined
    }
  })
}



const handleMetadataSaved = async () => {
  await reloadAll()
}

const openViewerTraceability = () => {
  if (!ensureCurrentDetailContext()) return
  const file = fileDetail.value
  if (!file || !isWorkingBrowserDetailCurrent.value || viewerIdentityError.value || String(file.id) !== controlledFileId.value) return
  const nextQuery = { ...route.query }
  delete nextQuery.viewer
  delete nextQuery.handling
  delete nextQuery.controlledPrint
  nextQuery.traceability = '1'
  nextQuery.traceScope = 'trace'
  nextQuery.returnTo = encodeURIComponent(route.fullPath)
  return router.push({ path: `/dcc/controlled-file/detail/${controlledFileId.value}`, query: nextQuery })
}

const openHistoryDetail = (id: number | string) => {
  if (!ensureCurrentDetailContext()) return
  const selected = fileDetail.value?.versionHistory?.find(version => String(version.id) === String(id))
  if (!selected) throw new Error('所选历史版本尚未正式读取')
  const applicationType = selected.changeType === 'NEW' ? 'UPLOAD' : selected.changeType === 'REVISION' ? 'REVISION' : undefined
  const intent = ['ACTIVE', 'SUPERSEDED', 'OBSOLETE'].includes(selected.status)
    || (selected.importSource === 'CONTROLLED_IMPORT' && selected.status === 'CONTROLLED_PENDING_EFFECTIVE')
    ? 'VERSION_HISTORY' : 'APPROVAL_HISTORY'
  const context = normalizeDccBodyReadContext(id, { intent, controlledFileId: String(id), expectedVersionNo: selected.versionNo,
    ...(intent === 'APPROVAL_HISTORY' ? { applicationType, bpmRound: selected.processInstanceId } : {}) })
  router.push(buildControlledFileViewerPath(id, 'version-history', route.fullPath, serializeDccBodyReadContext(id, context)))
}

const closeViewerMode = () => {
  const rawReturnTo = String(route.query.returnTo || '').trim()
  if (!rawReturnTo) return router.back()
  try {
    const returnTo = decodeURIComponent(rawReturnTo)
    if (!returnTo.startsWith('/') || returnTo.startsWith('//') || /[\\\u0000-\u001f]/.test(returnTo))
      throw new Error('返回来源不是有效的站内页面')
    const target = router.resolve(returnTo)
    if (!target.matched.length || target.matched.some(record => record.path.includes('(.*)')))
      throw new Error('返回来源页面未注册，请从原入口重新打开')
    return router.push(returnTo)
  } catch (error) {
    message.error(error instanceof Error ? error.message : String(error))
  }
}

const openBpmDetail = (actionProcessInstanceId?: string) => {
  if (!ensureCurrentDetailContext()) return
  const selection = resolveDetailReadSelection(controlledFileId.value, route.query)
  router.push({
    name: 'BpmProcessInstanceDetail',
    query: {
      id:
        actionProcessInstanceId ||
        selection.bpmRound ||
        fileDetail.value?.processInstanceId ||
        activeObsoleteAction.value?.bpmProcessInstanceId ||
        activePublishAction.value?.bpmProcessInstanceId,
      taskId: actionProcessInstanceId ? undefined : selection.taskId
    }
  })
}

const openWorkingFileInBrowser = () => {
  if (!ensureCurrentDetailContext()) return
  const file = fileDetail.value
  if (!file?.id) {
    return
  }
  if (!isWorkingBrowserDetailCurrent.value || String(file.id) !== controlledFileId.value) {
    message.error('当前文件详情尚未读取成功，请重新读取后进入检出 / 检入。')
    return
  }
  try {
    router.push(buildWorkingBrowserRoute(file))
  } catch (error) {
    message.error(error instanceof Error ? error.message : String(error))
  }
}

const openReturnedApplicantReworkInBrowser = () => openWorkingFileInBrowser()

const canPrepareFileApplication = computed(() => !rejectedUploadRestartOnly.value && !fileChangesLocked.value && fileDetail.value?.canEditFile === true
  && ['WORKING', 'ACTIVE', 'CONTROLLED_PENDING_EFFECTIVE'].includes(fileDetail.value.status))
const isRejectedUploadApplicationPage = computed(() => {
  const file = fileDetail.value
  const restartSourceId = file?.rejectedUploadApplicationId ?? file?.predecessorControlledFileId
  return route.query.management === '1' && route.query.restartApplication === '1'
    && file?.status === 'WORKING' && file.changeType === 'NEW' && Boolean(restartSourceId)
    && String(file.predecessorControlledFileId) === String(restartSourceId)
    && isWorkingBrowserDetailCurrent.value && isCurrentFileRequester.value && !pendingRevisions.value.length
    && showDetailManagementActions.value && !isExternalReviewProcess.value && canPrepareFileApplication.value
    && checkPermi(['dcc:controlled-file:submit', 'dcc:controlled-file:edit'])
})
const restartUploadEntryRequested = computed(() => route.query.management === '1' && route.query.restartApplication === '1'
  && !route.query.revisionIntent && (!fileDetail.value || fileDetail.value.changeType === 'NEW'))
const restartUploadEntryBlocker = computed(() => {
  const file = fileDetail.value
  if (accessExplanationError.value) return accessExplanationError.value
  if (!file || !isWorkingBrowserDetailCurrent.value) return '正在核对本次申请文件，请稍候。'
  const restartSourceId = file.rejectedUploadApplicationId ?? file.predecessorControlledFileId
  if (!restartSourceId) return '当前工作稿未返回原申请身份，无法打开重新申请表单。请从原申请的“重新发起本次任务”入口进入。'
  if (file.status !== 'WORKING' || String(file.predecessorControlledFileId) !== String(restartSourceId))
    return '当前打开的不是由已撤回或已驳回申请生成的重新申请工作稿。'
  if (!isCurrentFileRequester.value) return '仅原申请人可填写并重新提交本次申请。'
  if (file.canEditFile !== true || !checkPermi(['dcc:controlled-file:submit', 'dcc:controlled-file:edit']))
    return '当前账号缺少本文件编辑或提交权限，不能重新申请。'
  if (fileChangesLocked.value) return '文件已检出，请先处理检出状态，再重新申请。'
  if (pendingRevisions.value.length) return '已有变更申请正在办理，请先核对正在办理的申请。'
  return '当前文件不满足重新申请条件，请返回原申请核对状态。'
})
const canOpenRejectedUploadRestart = computed(() => Boolean(fileDetail.value?.rejectedUploadApplicationId ?? fileDetail.value?.predecessorControlledFileId)
  && rejectedUploadRestartOnly.value && isWorkingBrowserDetailCurrent.value && isCurrentFileRequester.value
  && fileDetail.value?.canEditFile === true && !fileChangesLocked.value && !pendingRevisions.value.length
  && showDetailManagementActions.value && !isExternalReviewProcess.value
  && checkPermi(['dcc:controlled-file:submit', 'dcc:controlled-file:edit']))
const applicationRestartLoading = ref(false)
const restartCurrentApplication = async (intent?: RevisionIntent) => {
  if (fileChangesLocked.value) { message.warning('文件已检出，请先检入或撤销检出后再办理变更'); return }
  const file = fileDetail.value
  if (file?.canEditFile !== true) {
    message.warning('当前账号未获本文件编辑授权，不能重新发起申请')
    return
  }
  if (!file || applicationRestartLoading.value || !ensureCurrentDetailContext()) return
  applicationRestartLoading.value = true
  try {
    const id = await prepareControlledFileApplicationRestart(file.rejectedUploadApplicationId ?? file.id)
    await router.push({ path: `/dcc/controlled-file/detail/${id}`, query: {
      management: '1', restartApplication: '1', ...(intent ? { revisionIntent: intent } : {})
    } })
  } finally { applicationRestartLoading.value = false }
}
const openRestartObsolete = async () => {
  const source = fileDetail.value?.revisionSourceControlledFileId
  if (!source || !ensureCurrentDetailContext()) return
  await router.push({ path: `/dcc/controlled-file/detail/${source}`, query: { management: '1', operation: 'obsolete' } })
}

const prepareApplicationBody = async (targetVersion?: string, intent?: RevisionIntent) => {
  if (fileChangesLocked.value) { message.warning('文件已检出，请先检入或撤销检出后再办理变更'); return }
  if (!targetVersion) return openWorkingFileInBrowser()
  if (!ensureCurrentDetailContext()) return
  const baseline = fileDetail.value
  try {
    if (!baseline || !intent) throw new Error('当前受控来源或变更类型尚未读取，请重新打开本次申请')
    const source = requireRevisionReworkSource(baseline.id, targetVersion, intent, baseline.versionHistory || [])
    const actual = await getControlledFile(source.id)
    if (fileDetail.value !== baseline || !ensureCurrentDetailContext()) return
    if (String(actual.id) !== String(source.id) || String(actual.masterId) !== String(baseline.masterId)
      || String(actual.revisionSourceControlledFileId) !== String(baseline.id)
      || actual.versionNo !== targetVersion || actual.revisionChangeType !== intent
      || !['REJECTED', 'WITHDRAWN', 'PENDING_APPLICANT_REWORK'].includes(actual.status))
      throw new Error('原变更申请身份或状态已变化，请重新读取后进入修正')
    if (actual.status === 'PENDING_APPLICANT_REWORK') {
      await router.push(buildWorkingBrowserRoute(actual))
      return
    }
    const id = await prepareControlledFileApplicationRestart(actual.id)
    await router.push({ path: `/dcc/controlled-file/detail/${id}`, query: { management: '1', restartApplication: '1', revisionIntent: intent } })
  } catch (error) {
    message.error(error instanceof Error ? error.message : String(error))
  }
}

const isDialogCancelled = (error: unknown) => error === 'cancel' || error === 'close'

const clearActionDialogFieldError = (field: string) => {
  delete actionDialog.fieldErrors[field]
}

const isPdfUploadFile = (file: { name: string; raw?: File }) =>
  file.raw?.type === 'application/pdf' || /\.pdf$/i.test(file.name)

const isEditableOutputFile = (fileName: string) =>
  /\.(doc|docx|xls|xlsx|dwg|sldprt|sldasm|slddrw)$/i.test(fileName)

const buildDetailUploadPreviewContext = (sessionId: string) => {
  if (!fileDetail.value?.categoryId) {
    throw new Error('当前文件缺少类别信息，无法创建上传凭证')
  }
  return {
    categoryId: fileDetail.value.categoryId,
    sessionId
  }
}

const hasLeafUploadDirectory = (
  nodes: ControlledFileUploadDirectoryNodeVO[],
  directoryId?: number
): boolean => {
  if (!directoryId) {
    return false
  }
  for (const node of nodes) {
    if (node.id === directoryId) {
      return node.leaf
    }
    if (node.children?.length && hasLeafUploadDirectory(node.children, directoryId)) {
      return true
    }
  }
  return false
}

const loadDocControlDirectoryTree = async () => {
  if (!fileDetail.value?.categoryId) {
    throw new Error('当前文件缺少类别信息，无法确认存入路径')
  }
  docControlDirectoryTreeLoading.value = true
  docControlDirectoryTreeOptions.value = []
  try {
    const directoryTree = await getControlledFileUploadDirectoryTree(fileDetail.value.categoryId)
    docControlDirectoryTreeOptions.value = directoryTree.children || []
    const currentDirectoryId = fileDetail.value.directoryId
    if (hasLeafUploadDirectory(docControlDirectoryTreeOptions.value, currentDirectoryId)) {
      fourthNodeUpload.confirmedDirectoryId = currentDirectoryId
    } else if (directoryTree.leafBinding) {
      fourthNodeUpload.confirmedDirectoryId = directoryTree.bindingDirectoryId
    }
  } finally {
    docControlDirectoryTreeLoading.value = false
  }
}

const cleanupDetailUploadSession = async (
  sessionId: string,
  hasTemporaryFile: boolean,
  requestId?: string,
  applyInlineError?: (message: string) => void
) => {
  if (!hasTemporaryFile) {
    return true
  }
  try {
    await cleanupControlledFileUploadSession(sessionId, requestId)
    return true
  } catch (error) {
    const errorMessage = resolveReadSideErrorMessage(error, '临时文件清理失败，请处理后再继续。')
    if (applyInlineError) {
      applyInlineError(errorMessage)
    } else {
      message.error(errorMessage)
    }
    return false
  }
}

const cleanupApplicantTrainingRecordUploadSession = async (
  sessionId = applicantTrainingRecordUploadSessionId.value,
  upload = applicantTrainingRecordDialog.file
) =>
  await cleanupDetailUploadSession(
    sessionId,
    Boolean(upload?.uploadTicket),
    upload?.requestId,
    (errorMessage) => {
      applicantTrainingRecordDialog.inlineError = errorMessage
    }
  )

const cleanupFourthNodeUploadSessions = async () => {
  const stampedCleaned = await cleanupDetailUploadSession(
    fourthNodeUploadSessionId.value,
    Boolean(fourthNodeUpload.stampedPdf?.uploadTicket),
    fourthNodeUpload.stampedPdf?.requestId,
    (errorMessage) => {
      actionDialog.inlineError = errorMessage
    }
  )
  if (!stampedCleaned) {
    return false
  }
  return await cleanupDetailUploadSession(
    externalOutputUploadSessionId.value,
    Boolean(externalReviewAction.outputFile?.uploadTicket),
    externalReviewAction.outputFile?.requestId,
    (errorMessage) => {
      actionDialog.inlineError = errorMessage
    }
  )
}

const resetFourthNodeUploads = () => {
  fourthNodeUploadSessionId.value = createControlledFileUploadSessionId()
  externalOutputUploadSessionId.value = createControlledFileUploadSessionId()
  stampedPdfFileList.value = []
  fourthNodeUpload.stampedPdf = undefined
  fourthNodeUpload.confirmedDirectoryId = undefined
  fourthNodeUpload.selectedDistributionScopes = []
  fourthNodeUpload.stampedLoading = false
  stampedPdfUploadRef.value?.clearFiles()
  externalOutputFileList.value = []
  externalReviewAction.reviewConclusion = ''
  externalReviewAction.conclusionComment = ''
  externalReviewAction.outputFile = undefined
  externalReviewAction.outputLoading = false
  externalOutputUploadRef.value?.clearFiles()
}

const handleStampedPdfExceed: UploadProps['onExceed'] = () => {
  message.error('只允许上传一个盖章 PDF')
}

const handleApplicantTrainingRecordExceed: UploadProps['onExceed'] = () => {
  message.error('只允许上传一个培训记录文件')
}

const handleStampedPdfChange: UploadProps['onChange'] = async (file, uploadFiles) => {
  if (!file.raw || fourthNodeUpload.stampedLoading) {
    return
  }
  const controlledFileId = fileDetail.value?.id
  const taskId = String(approvalTodoTask.value?.id || '')
  if (!controlledFileId || !taskId) {
    actionDialog.inlineError = '当前批准任务或文件版本缺失，请刷新后重试'
    return
  }
  const sessionPrefix = `dcc-approval:${controlledFileId}:${taskId.length}:${taskId}:`
  if (!fourthNodeUploadSessionId.value.startsWith(sessionPrefix)) {
    fourthNodeUploadSessionId.value = sessionPrefix + fourthNodeUploadSessionId.value
  }
  const sessionId = fourthNodeUploadSessionId.value
  const isCurrent = () => fileDetail.value?.id === controlledFileId &&
    String(approvalTodoTask.value?.id || '') === taskId && fourthNodeUploadSessionId.value === sessionId
  if (!isPdfUploadFile({ name: file.name, raw: file.raw as File })) {
    actionDialog.fieldErrors.stampedPdfUploadTicket = '盖章 PDF 必须为 PDF 格式'
    stampedPdfUploadRef.value?.clearFiles()
    stampedPdfFileList.value = []
    fourthNodeUpload.stampedPdf = undefined
    return
  }
  clearActionDialogFieldError('stampedPdfUploadTicket')
  stampedPdfFileList.value = uploadFiles.slice(-1)
  fourthNodeUpload.stampedPdf = undefined
  fourthNodeUpload.stampedLoading = true
  try {
    const uploaded = await uploadControlledFilePreview(
      file.raw as File,
      'APPROVAL_PDF',
      { ...buildDetailUploadPreviewContext(sessionId), controlledFileId, taskId }
    )
    if (isCurrent()) fourthNodeUpload.stampedPdf = uploaded
  } catch (error) {
    if (!isCurrent()) return
    stampedPdfFileList.value = []
    fourthNodeUpload.stampedPdf = undefined
    actionDialog.inlineError = resolveReadSideErrorMessage(
      error,
      '盖章 PDF 上传失败，请查看错误提示后重试。'
    )
  } finally {
    if (isCurrent()) fourthNodeUpload.stampedLoading = false
  }
}

const handleBeforeStampedPdfRemove: UploadProps['beforeRemove'] = async () => {
  return await cleanupDetailUploadSession(
    fourthNodeUploadSessionId.value,
    Boolean(fourthNodeUpload.stampedPdf?.uploadTicket),
    fourthNodeUpload.stampedPdf?.requestId,
    (errorMessage) => {
      actionDialog.inlineError = errorMessage
    }
  )
}

const handleStampedPdfRemove: UploadProps['onRemove'] = () => {
  stampedPdfFileList.value = []
  fourthNodeUpload.stampedPdf = undefined
  clearActionDialogFieldError('stampedPdfUploadTicket')
}

const clearApplicantTrainingRecordFieldError = (field: string) => {
  delete applicantTrainingRecordDialog.fieldErrors[field]
}

const requireApplicantTrainingRecordContext = () => {
  const fileId = fileDetail.value?.id
  const processInstanceId = fileDetail.value?.processInstanceId
  if (!canUploadApplicantTrainingRecord.value || !fileId || !processInstanceId) {
    throw new Error('当前文件或培训流程轮次缺失，请刷新后重新办理')
  }
  const prefix = trainingUploadSession(fileId, processInstanceId, 'n').slice(0, -1)
  if (!applicantTrainingRecordUploadSessionId.value.startsWith(prefix)) {
    applicantTrainingRecordUploadSessionId.value = trainingUploadSession(
      fileId,
      processInstanceId,
      generateUUID().replaceAll('-', '').slice(0, 16)
    )
  }
  return { fileId, processInstanceId, sessionId: applicantTrainingRecordUploadSessionId.value }
}

const handleApplicantTrainingRecordChange: UploadProps['onChange'] = async (file, uploadFiles) => {
  if (applicantTrainingRecordDialog.submitting) return
  if (!file.raw) {
    return
  }
  let context: ReturnType<typeof requireApplicantTrainingRecordContext>
  try {
    context = requireApplicantTrainingRecordContext()
  } catch (error) {
    applicantTrainingRecordDialog.inlineError = resolveReadSideErrorMessage(error, '培训上传上下文缺失')
    return
  }
  const requestSequence = ++applicantTrainingRecordUploadSequence
  const { fileId, processInstanceId, sessionId } = context
  const isCurrentApplicantTrainingRecordUpload = () =>
    requestSequence === applicantTrainingRecordUploadSequence &&
    applicantTrainingRecordUploadSessionId.value === sessionId &&
    applicantTrainingRecordDialog.visible &&
    canUploadApplicantTrainingRecord.value &&
    fileDetail.value?.id === fileId &&
    fileDetail.value?.processInstanceId === processInstanceId
  clearApplicantTrainingRecordFieldError('trainingRecordUploadTicket')
  applicantTrainingRecordDialog.inlineError = ''
  applicantTrainingRecordFileList.value = uploadFiles.slice(-1)
  applicantTrainingRecordDialog.file = undefined
  applicantTrainingRecordDialog.uploading = true
  try {
    const uploaded = await uploadControlledFilePreview(
      file.raw as File,
      'TRAINING_RECORD',
      { ...buildDetailUploadPreviewContext(sessionId), controlledFileId: fileId }
    )
    if (!isCurrentApplicantTrainingRecordUpload()) {
      try {
        await cleanupControlledFileUploadTicket(sessionId, uploaded.uploadTicket, uploaded.requestId)
      } catch (error) {
        message.error(resolveReadSideErrorMessage(error, '已取消的培训记录临时文件清理失败，请联系管理员处理。'))
      }
      return
    }
    applicantTrainingRecordDialog.file = uploaded
  } catch (error) {
    if (isCurrentApplicantTrainingRecordUpload()) {
      applicantTrainingRecordFileList.value = []
      applicantTrainingRecordDialog.file = undefined
      applicantTrainingRecordDialog.inlineError = resolveReadSideErrorMessage(
        error,
        '培训记录上传失败，请查看错误提示后重试。'
      )
    }
  } finally {
    if (isCurrentApplicantTrainingRecordUpload()) {
      applicantTrainingRecordDialog.uploading = false
    }
  }
}

const handleBeforeApplicantTrainingRecordRemove: UploadProps['beforeRemove'] = async () => {
  if (applicantTrainingRecordDialog.submitting) return false
  const sessionId = applicantTrainingRecordUploadSessionId.value
  const upload = applicantTrainingRecordDialog.file
  applicantTrainingRecordUploadSequence += 1
  applicantTrainingRecordUploadSessionId.value = createControlledFileUploadSessionId()
  applicantTrainingRecordDialog.uploading = false
  applicantTrainingRecordDialog.file = undefined
  const cleaned = await cleanupApplicantTrainingRecordUploadSession(sessionId, upload)
  if (!cleaned) {
    applicantTrainingRecordUploadSequence += 1
    applicantTrainingRecordUploadSessionId.value = sessionId
    applicantTrainingRecordDialog.file = upload
  }
  return cleaned
}

const handleApplicantTrainingRecordRemove: UploadProps['onRemove'] = () => {
  applicantTrainingRecordFileList.value = []
  applicantTrainingRecordDialog.file = undefined
  clearApplicantTrainingRecordFieldError('trainingRecordUploadTicket')
}

const handleExternalOutputFileChange: UploadProps['onChange'] = async (file, uploadFiles) => {
  if (!file.raw) {
    return
  }
  if (!isEditableOutputFile(file.name)) {
    actionDialog.fieldErrors.outputUploadTicket = '输出文件必须为可编辑源文件'
    externalOutputUploadRef.value?.clearFiles()
    externalOutputFileList.value = []
    externalReviewAction.outputFile = undefined
    return
  }
  clearActionDialogFieldError('outputUploadTicket')
  externalOutputFileList.value = uploadFiles.slice(-1)
  externalReviewAction.outputFile = undefined
  externalReviewAction.outputLoading = true
  try {
    externalReviewAction.outputFile = await uploadControlledFilePreview(
      file.raw as File,
      'EXTERNAL_REVIEW_OUTPUT',
      buildDetailUploadPreviewContext(externalOutputUploadSessionId.value)
    )
  } catch (error) {
    externalOutputFileList.value = []
    externalReviewAction.outputFile = undefined
    actionDialog.inlineError = resolveReadSideErrorMessage(
      error,
      '输出文件上传失败，请查看错误提示后重试。'
    )
  } finally {
    externalReviewAction.outputLoading = false
  }
}

const handleBeforeExternalOutputFileRemove: UploadProps['beforeRemove'] = async () => {
  return await cleanupDetailUploadSession(
    externalOutputUploadSessionId.value,
    Boolean(externalReviewAction.outputFile?.uploadTicket),
    externalReviewAction.outputFile?.requestId,
    (errorMessage) => {
      actionDialog.inlineError = errorMessage
    }
  )
}

const handleExternalOutputFileRemove: UploadProps['onRemove'] = () => {
  externalOutputFileList.value = []
  externalReviewAction.outputFile = undefined
  clearActionDialogFieldError('outputUploadTicket')
}

const resetTaskActionReadiness = () => {
  taskActionReadinessRequestSeq++
  taskActionReadiness.loading = false
  taskActionReadiness.ready = false
  taskActionReadiness.finalApproval = false
  taskActionReadiness.blockers = []
  taskActionReadiness.error = ''
}

const applyTaskActionReadinessFieldErrors = () => {
  const fieldErrors: Record<string, string> = {}
  taskActionReadiness.blockers.forEach((blocker) => {
    if (blocker.reasonCode === 'STAMPED_PDF_REQUIRED') {
      fieldErrors.stampedPdfUploadTicket = blocker.message
    } else if (blocker.reasonCode.startsWith('CONFIRMED_DIRECTORY_')) {
      fieldErrors.confirmedDirectoryId = blocker.message
    } else if (blocker.reasonCode.startsWith('DISTRIBUTION_SCOPE_')) {
      fieldErrors.selectedDistributionScopes = blocker.message
    }
  })
  actionDialog.fieldErrors = {
    ...actionDialog.fieldErrors,
    ...fieldErrors
  }
}

const refreshTaskActionReadiness = async () => {
  const taskId = String(approvalTodoTask.value?.id || '').trim()
  if (!taskId) {
    resetTaskActionReadiness()
    taskActionReadiness.error = '当前没有可校验的审批任务'
    return false
  }
  const requestSeq = ++taskActionReadinessRequestSeq
  const requestGeneration = actionDialogGeneration, requestContext = actionDialogContextKey.value
  const requestFileId = controlledFileId.value
  const isCurrentReadiness = () => requestSeq === taskActionReadinessRequestSeq && requestGeneration === actionDialogGeneration
    && requestContext === actionDialogContextKey.value && actionDialog.visible
  taskActionReadiness.loading = true
  taskActionReadiness.error = ''
  try {
    const readiness = await getControlledFileTaskActionReadiness(requestFileId, {
      taskId,
      sessionId: fourthNodeUpload.stampedPdf?.sessionId,
      stampedPdfUploadTicket: fourthNodeUpload.stampedPdf?.uploadTicket
    })
    if (!isCurrentReadiness()) {
      return false
    }
    taskActionReadiness.ready = readiness.ready
    taskActionReadiness.finalApproval = readiness.finalApproval
    taskActionReadiness.blockers = readiness.blockers || []
    applyTaskActionReadinessFieldErrors()
    return readiness.ready
  } catch (error) {
    if (isCurrentReadiness()) {
      taskActionReadiness.ready = false
      taskActionReadiness.finalApproval = isFourthNodeApprovalTask.value
      taskActionReadiness.blockers = []
      taskActionReadiness.error = resolveReadSideErrorMessage(
        error,
        '审批条件校验失败，请处理配置或网络错误后重试。'
      )
    }
    return false
  } finally {
    if (isCurrentReadiness()) {
      taskActionReadiness.loading = false
    }
  }
}

const resetApplicantTrainingRecordDialog = () => {
  applicantTrainingRecordUploadSequence += 1
  applicantTrainingRecordUploadSessionId.value = createControlledFileUploadSessionId()
  applicantTrainingRecordFileList.value = []
  applicantTrainingRecordDialog.file = undefined
  applicantTrainingRecordDialog.uploading = false
  applicantTrainingRecordDialog.inlineError = ''
  applicantTrainingRecordDialog.fieldErrors = {}
  applicantTrainingRecordUploadRef.value?.clearFiles()
}

const openApplicantTrainingRecordDialog = () => {
  if (!canUploadApplicantTrainingRecord.value) {
    message.warning('当前状态不可上传培训记录')
    return
  }
  if (!ensureDetailActionAllowed('UPLOAD_TRAINING_RECORD', '上传培训记录')) {
    return
  }
  applicantTrainingRecordDialog.visible = true
  applicantTrainingRecordDialog.submitting = false
  resetApplicantTrainingRecordDialog()
}

const closeApplicantTrainingRecordDialog = async (submitted: boolean | MouseEvent = false) => {
  if (submitted !== true && applicantTrainingRecordDialog.submitting) return
  if (submitted !== true) {
    const sessionId = applicantTrainingRecordUploadSessionId.value
    const upload = applicantTrainingRecordDialog.file
    applicantTrainingRecordUploadSequence += 1
    applicantTrainingRecordUploadSessionId.value = createControlledFileUploadSessionId()
    applicantTrainingRecordDialog.uploading = false
    applicantTrainingRecordDialog.file = undefined
    if (!(await cleanupApplicantTrainingRecordUploadSession(sessionId, upload))) {
      applicantTrainingRecordUploadSequence += 1
      applicantTrainingRecordUploadSessionId.value = sessionId
      applicantTrainingRecordDialog.file = upload
      return
    }
  }
  applicantTrainingRecordDialog.visible = false
  applicantTrainingRecordDialog.submitting = false
  resetApplicantTrainingRecordDialog()
}

const submitApplicantTrainingRecordDialog = async () => {
  if (applicantTrainingRecordDialog.submitting) return
  if (applicantTrainingRecordDialog.uploading) {
    applicantTrainingRecordDialog.inlineError = '培训记录仍在上传，请等待上传完成。'
    return
  }
  if (!applicantTrainingRecordDialog.file?.uploadTicket) {
    applicantTrainingRecordDialog.fieldErrors = { trainingRecordUploadTicket: '请上传培训记录' }
    applicantTrainingRecordDialog.inlineError = '请上传培训记录'
    return
  }
  let context: ReturnType<typeof requireApplicantTrainingRecordContext>
  try {
    context = requireApplicantTrainingRecordContext()
    if (applicantTrainingRecordDialog.file.sessionId !== context.sessionId) {
      throw new Error('培训记录不属于当前文件及流程轮次，请重新上传')
    }
  } catch (error) {
    applicantTrainingRecordDialog.inlineError = resolveReadSideErrorMessage(error, '培训记录上下文已变化')
    return
  }
  const upload = applicantTrainingRecordDialog.file
  const isCurrent = () =>
    fileDetail.value?.id === context.fileId &&
    fileDetail.value?.processInstanceId === context.processInstanceId &&
    applicantTrainingRecordUploadSessionId.value === context.sessionId &&
    applicantTrainingRecordDialog.visible
  applicantTrainingRecordDialog.submitting = true
  applicantTrainingRecordDialog.inlineError = ''
  applicantTrainingRecordDialog.fieldErrors = {}
  try {
    const saved = await uploadControlledFileTrainingRecord(context.fileId, {
      sessionId: context.sessionId,
      trainingRecordUploadTicket: upload.uploadTicket
    })
    if (!isCurrent()) return
    if (saved !== true) throw new Error('培训记录绑定未确认成功，请刷新后核对')
    message.success('培训记录已上传')
    await closeApplicantTrainingRecordDialog(true)
    await reloadAll()
  } catch (error) {
    if (!isCurrent()) return
    applicantTrainingRecordDialog.inlineError = resolveReadSideErrorMessage(
      error,
      '培训记录上传失败，请查看错误提示后重试。'
    )
  } finally {
    if (isCurrent()) applicantTrainingRecordDialog.submitting = false
  }
}

const handleWithdraw = async () => {
  if (withdrawLoading.value || !canWithdraw.value || !ensureDetailActionAllowed('WITHDRAW', '撤回申请')) {
    return
  }
  const requestedId = controlledFileId.value
  const requestedRoute = route.fullPath
  try {
    const { value: reason } = await message.prompt('请输入撤回原因。进入文控审核节点后不能撤回。', '撤回本次申请', {
      inputType: 'textarea', inputValidator: (value: string) => Boolean(value?.trim()) || '撤回原因不能为空'
    })
    if (requestedId !== controlledFileId.value || requestedRoute !== route.fullPath
      || !canWithdraw.value || !ensureDetailActionAllowed('WITHDRAW', '撤回申请')) return
    withdrawLoading.value = true
    await withdrawControlledFile(requestedId, { reason: reason.trim(), processInstanceId: fileDetail.value!.processInstanceId! })
    message.success('撤回成功')
    await reloadAll()
  } catch (error) {
    if (!isDialogCancelled(error)) {
      message.error(resolveReadSideErrorMessage(error, '撤回失败，请查看错误提示后重试。'))
    }
  } finally {
    withdrawLoading.value = false
  }
}

const cancelActiveObsoleteAction = async () => {
  const activeAction = activeObsoleteAction.value
  if (!activeAction?.bpmProcessInstanceId) {
    message.warning('当前作废申请缺少 BPM 流程，无法撤回')
    return
  }
  try {
    const requestedRoute = route.fullPath
    const { value: reason } = await message.prompt('请输入撤回原因。撤回后原受控版本保持不变。', '撤回本次作废申请', {
      inputType: 'textarea', inputValidator: (value: string) => Boolean(value?.trim()) || '撤回原因不能为空'
    })
    if (requestedRoute !== route.fullPath || activeAction.bpmProcessInstanceId !== activeObsoleteAction.value?.bpmProcessInstanceId) return
    obsoleteCancelLoading.value = true
    await withdrawObsoleteApplication(controlledFileId.value, {
      processInstanceId: activeAction.bpmProcessInstanceId, reason: reason.trim()
    })
    message.success('作废申请已撤回')
    activeObsoleteAction.value = null
    await reloadAll()
  } catch (error) {
    if (!isDialogCancelled(error)) {
      message.error(resolveReadSideErrorMessage(error, '作废申请撤回失败，请查看错误提示后重试。'))
    }
  } finally {
    obsoleteCancelLoading.value = false
  }
}

const cancelActivePublishAction = async () => {
  const activeAction = activePublishAction.value
  if (!activeAction?.bpmProcessInstanceId) {
    message.warning('当前生效申请缺少 BPM 流程，无法撤回')
    return
  }
  try {
    await message.confirm('确认撤回当前生效申请吗？撤回后候选版本保持待生效处理。')
    publishCancelLoading.value = true
    await ProcessInstanceApi.cancelProcessInstanceByStartUser(
      activeAction.bpmProcessInstanceId,
      '提交人主动撤回生效申请'
    )
    message.success('生效申请已撤回')
    activePublishAction.value = null
    await reloadAll()
  } catch (error) {
    if (!isDialogCancelled(error)) {
      message.error(resolveReadSideErrorMessage(error, '生效申请撤回失败，请查看错误提示后重试。'))
    }
  } finally {
    publishCancelLoading.value = false
  }
}

const validateExternalReviewConclusion = () => {
  if (!shouldCollectExternalReviewConclusion.value) {
    return true
  }
  const fieldErrors: Record<string, string> = {}
  if (!externalReviewAction.reviewConclusion) {
    fieldErrors.reviewConclusion = '请选择评审结论'
  }
  if (!externalReviewAction.outputFile?.uploadTicket) {
    fieldErrors.outputUploadTicket = '请上传输出文件'
  }
  if (Object.keys(fieldErrors).length === 0) {
    return true
  }
  actionDialog.fieldErrors = {
    ...actionDialog.fieldErrors,
    ...fieldErrors
  }
  actionDialog.inlineError = Object.values(fieldErrors)[0]
  return false
}

const handleDeleteWithdrawnFlow = async () => {
  try {
    await message.confirm('确认删除流程吗？删除后该撤回记录将不再出现在业务列表，BPM 历史仍保留。')
    deleteWithdrawnLoading.value = true
    await deleteWithdrawnControlledFile(controlledFileId.value)
    message.success('删除流程成功')
    await router.push({ name: 'DccControlledFileBrowser' })
  } catch (error) {
    if (!isDialogCancelled(error)) {
      message.error(resolveReadSideErrorMessage(error, '删除流程失败，请查看错误提示后重试。'))
    }
  } finally {
    deleteWithdrawnLoading.value = false
  }
}

const handleResubmitWithdrawnFlow = async () => {
  if (['dcc-controlled-file-upload', 'dcc-controlled-file-revision'].includes(fileDetail.value?.processDefinitionKey || '')) {
    await restartCurrentApplication()
    return
  }
  try {
    await message.confirm('确认重新提交该撤回流程吗？系统将创建新的 BPM 流程实例。')
    resubmitWithdrawnLoading.value = true
    const newFileId = await resubmitWithdrawnControlledFile(controlledFileId.value)
    message.success('重新提交成功')
    const selected = await getControlledFile(newFileId)
    const context = normalizeDccBodyReadContext(newFileId, { intent: 'AUTHORING', controlledFileId: String(selected.id),
      expectedVersionNo: selected.versionNo, ...(selected.processInstanceId ? {
        applicationType: selected.changeType === 'NEW' ? 'UPLOAD' : selected.changeType === 'REVISION' ? 'REVISION' : undefined,
        bpmRound: selected.processInstanceId
      } : {}) })
    await router.push(buildControlledFileViewerPath(newFileId, 'resubmit-withdrawn-flow', route.fullPath,
      serializeDccBodyReadContext(newFileId, context)))
  } catch (error) {
    if (!isDialogCancelled(error)) {
      message.error(resolveReadSideErrorMessage(error, '重新提交失败，请查看错误提示后重试。'))
    }
  } finally {
    resubmitWithdrawnLoading.value = false
  }
}

const handleRetryStamp = async () => {
  try {
    await message.confirm('确认重试当前受控文件的生效处理吗？')
    retryStampLoading.value = true
    await retryControlledFileStamp(controlledFileId.value)
    message.success('已重新发起生效处理')
    await reloadAll()
  } catch (error) {
    if (!isDialogCancelled(error)) {
      message.error(resolveReadSideErrorMessage(error, '重试生效失败，请查看错误提示后重试。'))
    }
  } finally {
    retryStampLoading.value = false
  }
}

const loadPublishStartUserSelectTasks = async () => {
  publishDialog.startUserSelectTasks = []
  publishDialog.startUserSelectAssignees = {}
  const context = buildPublishBusinessActionContext(fileDetail.value)
  if (!context) {
    throw new Error('当前候选版本缺少平台动作上下文，无法解析发布审批人。')
  }
  const resolution = await resolveBusinessAction(context)
  if (!resolution.requiresBpm || !resolution.bpmProcessKey) {
    return
  }
  const processDefinition = await DefinitionApi.getProcessDefinition(undefined, resolution.bpmProcessKey)
  if (!processDefinition?.id) {
    throw new Error('发布审批流程未配置，请联系管理员。')
  }
  const approvalDetail = await ProcessInstanceApi.getApprovalDetail({
    processDefinitionId: processDefinition.id,
    activityId: NodeId.START_USER_NODE_ID,
    processVariablesStr: JSON.stringify({
      controlledFileId: controlledFileId.value,
      actionCode: 'PUBLISH'
    })
  })
  publishDialog.startUserSelectTasks =
    approvalDetail?.activityNodes?.filter(
      (node: ProcessInstanceApi.ApprovalNodeInfo) =>
        CandidateStrategy.START_USER_SELECT === node.candidateStrategy
    ) || []
  for (const task of publishDialog.startUserSelectTasks) {
    publishDialog.startUserSelectAssignees[task.id] = []
  }
}

const openObsoleteDialog = async () => {
  if (!canSubmitObsoleteAction.value) {
    message.warning(obsoleteActionLockDescription.value || '当前文件暂不能发起作废申请')
    return
  }
  obsoleteDialog.visible = true
}

const openPublishDialog = async () => {
  if (!canSubmitPublishAction.value) {
    message.warning(publishActionLockDescription.value || '当前候选版本暂不能提交生效申请')
    return
  }
  publishDialog.visible = true
  publishDialog.submitting = false
  publishDialog.inlineError = ''
  publishDialog.reason = ''
  publishDialog.idempotencyKey = `DCC-PUBLISH-${controlledFileId.value}-${generateUUID()}`
  publishDialog.startUserSelectTasks = []
  publishDialog.startUserSelectAssignees = {}
  try {
    await loadPublishStartUserSelectTasks()
  } catch (error) {
    publishDialog.inlineError = resolveReadSideErrorMessage(
      error,
      '生效处理审批人加载失败，请查看错误提示后重试。'
    )
  }
}

const closePublishDialog = () => {
  publishDialog.visible = false
  publishDialog.submitting = false
  publishDialog.inlineError = ''
  publishDialog.reason = ''
  publishDialog.idempotencyKey = ''
  publishDialog.startUserSelectTasks = []
  publishDialog.startUserSelectAssignees = {}
}

const submitPublishDialog = async () => {
  const reason = publishDialog.reason.trim()
  if (!reason) {
    publishDialog.inlineError = '请输入生效说明'
    return
  }
  if (!canSubmitPublishAction.value) {
    publishDialog.inlineError = publishActionLockDescription.value || '当前候选版本暂不能提交生效申请'
    return
  }
  for (const task of publishDialog.startUserSelectTasks) {
    const assignees = publishDialog.startUserSelectAssignees[task.id]
    if (!Array.isArray(assignees) || assignees.length === 0) {
      publishDialog.inlineError = `请选择${task.name}审批人`
      return
    }
  }
  publishDialog.submitting = true
  publishDialog.inlineError = ''
  try {
    if (!publishDialog.idempotencyKey) {
      publishDialog.idempotencyKey = `DCC-PUBLISH-${controlledFileId.value}-${generateUUID()}`
    }
    const instance = await publishControlledFile(controlledFileId.value, {
      reason,
      idempotencyKey: publishDialog.idempotencyKey,
      startUserSelectAssignees: publishDialog.startUserSelectAssignees
    })
    activePublishAction.value = instance
    message.success(
      instance.status === 'EFFECTIVE'
        ? '当前版本已正式生效'
        : '生效申请已提交，等待审批通过后生效'
    )
    closePublishDialog()
    await reloadAll()
  } catch (error) {
    publishDialog.inlineError = resolveReadSideErrorMessage(
      error,
      '生效申请提交失败，请查看错误提示后重试。'
    )
  } finally {
    publishDialog.submitting = false
  }
}

const handleAcknowledgeTraining = async () => {
  if (!ensureDetailActionAllowed('ACKNOWLEDGE_TRAINING', '确认培训')) {
    return
  }
  try {
    await message.confirm('确认完成当前版本培训并提交确认吗？')
    trainingAckLoading.value = true
    await acknowledgeControlledFileTraining(controlledFileId.value)
    message.success('培训确认已提交')
    await reloadAll()
  } catch (error) {
    if (!isDialogCancelled(error)) {
      message.error(resolveReadSideErrorMessage(error, '培训确认失败，请查看错误提示后重试。'))
    }
  } finally {
    trainingAckLoading.value = false
  }
}

const workflowDistributionVisible = ref(false)
const canReadDistributionReceipts = computed(() => canReadControlledDistributionReceipts(fileDetail.value,
  checkPermi(['dcc:controlled-file:distribute', 'dcc:controlled-file:edit'])))
const readDistributionAuthorityKey = () => JSON.stringify([String(currentUserId.value),
  String(getVisitTenantId() || getTenantId() || ''), canReadDistributionReceipts.value])
const distributionReceiptReader = createDistributionReceiptReader(() => {
  const file = fileDetail.value
  return workflowDistributionVisible.value && canReadDistributionReceipts.value && file?.processInstanceId ? {
    fileId: String(file.id), processInstanceId: file.processInstanceId, versionNo: file.versionNo,
    authorityKey: readDistributionAuthorityKey()
  } : undefined
}, getDistributionRecipientReceipts, getAutomaticDistributionResult)
watch(() => JSON.stringify([workflowDistributionVisible.value, readDistributionAuthorityKey()]), () => {
  distributionReceiptReader.clear()
  if (!canReadDistributionReceipts.value) workflowDistributionVisible.value = false
}, { flush: 'sync' })
const retryCurrentAutomaticDistribution = (request: AutomaticDistributionRetryRequest) =>
  distributionReceiptReader.retry(request, retryAutomaticDistribution,
    () => workflowDistributionVisible.value && canReadDistributionReceipts.value)
const handleAutomaticDistributionRetried = async (result: Awaited<ReturnType<typeof retryAutomaticDistribution>>) => {
  const file = fileDetail.value
  if (!workflowDistributionVisible.value || !canReadDistributionReceipts.value || !file
    || String(result.controlledFileId) !== String(file.id) || result.versionNo !== file.versionNo
    || result.approvalProcessInstanceId !== file.processInstanceId) return
  const context = { fileId: String(file.id), versionNo: file.versionNo,
    processInstanceId: file.processInstanceId, authorityKey: readDistributionAuthorityKey() }
  try { await reloadAll() }
  catch (cause) {
    const current = fileDetail.value
    if (workflowDistributionVisible.value && canReadDistributionReceipts.value && current
      && String(current.id) === context.fileId && current.versionNo === context.versionNo
      && current.processInstanceId === context.processInstanceId && readDistributionAuthorityKey() === context.authorityKey)
      distributionReceiptReader.state.automaticResultError = `重试回执已收到，但文件详情刷新失败：${resolveReadSideErrorMessage(cause, '请重新读取当前版本')}`
  }
}
const openDistributionReceipts = async () => {
  if (!canReadDistributionReceipts.value) {
    message.error('当前账号缺少逐人发送与签收记录的查看资格。')
    return
  }
  workflowDistributionVisible.value = true
  await distributionReceiptReader.load()
}
const handleApplicationSubmitted = async (id: string) => {
  const submittedId = requireSubmittedApplicationId(id)
  message.success('本次申请已正式提交')
  if (submittedId === controlledFileId.value) await reloadAll()
  else await router.push(buildSubmittedApplicationRoute(submittedId, route.query))
}

const resetPaperDistributionIssueDialog = () => {
  paperDistributionIssueDialog.submitting = false
  paperDistributionIssueDialog.inlineError = ''
  paperDistributionIssueDialog.fieldErrors = {}
  paperDistributionIssueDialog.distributionId = undefined
  paperDistributionIssueDialog.form.recipientUserIds = []
}

const handleAcknowledgePaperDistribution = (distributionId: number) => {
  resetPaperDistributionIssueDialog()
  paperDistributionIssueDialog.distributionId = distributionId
  paperDistributionIssueDialog.visible = true
}

const closePaperDistributionIssueDialog = () => {
  paperDistributionIssueDialog.visible = false
  resetPaperDistributionIssueDialog()
}

const validatePaperDistributionIssueDialog = () => {
  const errors: Record<string, string> = {}
  if (!paperDistributionIssueDialog.form.recipientUserIds.length) {
    errors.recipientUserIds = '请选择纸质接收人'
  }
  paperDistributionIssueDialog.fieldErrors = errors
  paperDistributionIssueDialog.inlineError = Object.values(errors)[0] || ''
  return Object.keys(errors).length === 0
}

const submitPaperDistributionIssueDialog = async () => {
  if (
    !paperDistributionIssueDialog.distributionId ||
    !validatePaperDistributionIssueDialog()
  ) {
    return
  }
  const distributionId = paperDistributionIssueDialog.distributionId
  paperDistributionIssueDialog.submitting = true
  paperDistributionIssueDialog.inlineError = ''
  paperDistributionAckLoadingId.value = distributionId
  try {
    await acknowledgePaperDistribution(controlledFileId.value, distributionId, {
      recipientUserIds: paperDistributionIssueDialog.form.recipientUserIds
    })
    message.success('纸质发放已登记')
    closePaperDistributionIssueDialog()
    await reloadAll()
  } catch (error) {
    paperDistributionIssueDialog.inlineError = resolveReadSideErrorMessage(
      error,
      '纸质发放登记失败，请查看错误提示后重试。'
    )
  } finally {
    paperDistributionIssueDialog.submitting = false
    if (paperDistributionAckLoadingId.value === distributionId) {
      paperDistributionAckLoadingId.value = undefined
    }
  }
}

const handleRecoverPaperDistribution = async (distributionId: number) => {
  try {
    await message.confirm('确认当前纸质文件已回收并更新状态吗？')
    paperDistributionRecoverLoadingId.value = distributionId
    await recoverPaperDistribution(controlledFileId.value, distributionId)
    message.success('纸质文件回收状态已更新')
    await reloadAll()
  } catch (error) {
    if (!isDialogCancelled(error)) {
      message.error(resolveReadSideErrorMessage(error, '纸质文件回收确认失败，请查看错误提示后重试。'))
    }
  } finally {
    if (paperDistributionRecoverLoadingId.value === distributionId) {
      paperDistributionRecoverLoadingId.value = undefined
    }
  }
}

const getDistributionStatusTagType = (status: string | undefined) => {
  if (status === 'ACKNOWLEDGED' || status === 'RECOVERED') {
    return 'success'
  }
  if (status === 'READ') {
    return 'primary'
  }
  if (status === 'SENT') {
    return 'warning'
  }
  return 'info'
}

const getPaperDistributionRecipientNames = (distribution: ControlledFileDistributionStatusVO) => {
  const userIds = (distribution.recipients || []).length
    ? (distribution.recipients || []).map((recipient) => recipient.userId)
    : distribution.recipientUserIds || []
  if (!userIds.length) {
    return '-'
  }
  return userIds.map((userId) => userNameMap.value.get(userId) || '用户姓名未记录').join('、')
}

const getDistributionRecipientDisplay = (distribution: ControlledFileDistributionStatusVO) => {
  if (distribution.distributionMedium === 'PAPER') {
    return getPaperDistributionRecipientNames(distribution)
  }
  return getDistributionRecipientSummary(distribution, userNameMap.value)
}

const getCurrentElectronicReceiptRecipient = (
  distribution: ControlledFileDistributionStatusVO
): ControlledFileDistributionRecipientStatusVO | undefined => {
  if (distribution.distributionMedium !== 'PUBLIC_FOLDER') {
    return undefined
  }
  return (distribution.recipients || []).find((recipient) => recipient.userId === currentUserId.value
    && recipient.recipientRole === 'SIGNER' && !recipient.acknowledgedAt)
}

const getCurrentLeaderRecipient = (distribution: ControlledFileDistributionStatusVO) =>
  distribution.distributionMedium === 'PUBLIC_FOLDER'
    ? (distribution.recipients || []).find((recipient) => recipient.userId === currentUserId.value
      && recipient.recipientRole === 'DEPARTMENT_LEADER')
    : undefined

const hasAssignedSigners = (distribution: ControlledFileDistributionStatusVO) =>
  (distribution.recipients || []).some((recipient) => recipient.recipientRole === 'SIGNER')

const openReceiptAssignmentDialog = async (distribution: ControlledFileDistributionStatusVO) => {
  const leader = getCurrentLeaderRecipient(distribution)
  if (!fileDetail.value || !leader) return
  receiptAssignmentDialog.visible = true
  receiptAssignmentDialog.loadingOptions = true
  receiptAssignmentDialog.inlineError = ''
  receiptAssignmentDialog.distributionId = distribution.id
  receiptAssignmentDialog.recipientId = leader.id
  receiptAssignmentDialog.userIds = []
  try {
    receiptAssignmentDialog.options = await getDistributionAssignableUsers(fileDetail.value.id, distribution.id, leader.id)
  } catch (error) {
    receiptAssignmentDialog.options = []
    receiptAssignmentDialog.inlineError = resolveDccApprovalSignatureErrorMessage(error, '读取本部门可用签收人失败')
  } finally {
    receiptAssignmentDialog.loadingOptions = false
  }
}

const submitReceiptAssignment = async () => {
  const fileId = fileDetail.value?.id
  const { distributionId, recipientId, userIds } = receiptAssignmentDialog
  if (!fileId || !distributionId || !recipientId || !userIds.length) {
    receiptAssignmentDialog.inlineError = '请选择至少一名签收人。'
    return
  }
  receiptAssignmentDialog.submitting = true
  receiptAssignmentDialog.inlineError = ''
  try {
    await createDistributionRecipientSignTask(fileId, distributionId, recipientId, { userIds })
    receiptAssignmentDialog.visible = false
    await reloadAll()
  } catch (error) {
    receiptAssignmentDialog.inlineError = resolveDccApprovalSignatureErrorMessage(error, '指定签收人失败')
  } finally {
    receiptAssignmentDialog.submitting = false
  }
}

const getCurrentDistributionRecipient = (
  distribution: ControlledFileDistributionStatusVO
): ControlledFileDistributionRecipientStatusVO | undefined => {
  if (distribution.distributionMedium !== 'PUBLIC_FOLDER') {
    return undefined
  }
  return (distribution.recipients || []).find((recipient) => recipient.userId === currentUserId.value)
}

const hasDistributionRowAction = (distribution: ControlledFileDistributionStatusVO) => {
  return (
    Boolean(getCurrentElectronicReceiptRecipient(distribution)) ||
    Boolean(getCurrentDistributionRecipient(distribution)) ||
    (distribution.distributionMedium === 'PAPER' &&
      distribution.status !== 'ACKNOWLEDGED' &&
      distribution.status !== 'RECOVERED') ||
    (distribution.distributionMedium === 'PAPER' && distribution.status === 'ACKNOWLEDGED')
  )
}

const getDistributionRecoverUserSummary = (distribution: ControlledFileDistributionStatusVO) => {
  if (!distribution.recoveredBy) {
    return '-'
  }
  return userNameMap.value.get(distribution.recoveredBy) || '用户姓名未记录'
}

const distributionStatusRows = computed(() =>
  (fileDetail.value?.distributionStatuses || []).map((distribution) => {
    const departmentName = deptNameMap.value.get(distribution.departmentId) || '部门名称未记录'
    const recipientText = getDistributionRecipientDisplay(distribution)
    const distributionSummaryText = [
      getDistributionStatusLabel(distribution.status, fileDetail.value),
      getDistributionMediumLabel(distribution.distributionMedium),
      getDistributionAckUserSummary(distribution, userNameMap.value),
      formatControlledFileDateTime(distribution.acknowledgedAt)
    ].join(' ')
    const recoverySummaryText = [
      getDistributionRecoverUserSummary(distribution),
      formatControlledFileDateTime(distribution.recoveredAt)
    ].join(' ')
    return {
      ...distribution,
      departmentName,
      recipientText,
      distributionSummaryText,
      recoverySummaryText
    }
  })
)
const pagedDistributionStatusRows = computed(() =>
  getPagedDetailRows(
    distributionStatusRows.value,
    distributionStatusListState.pageNo,
    distributionStatusListState.pageSize
  )
)

const resetElectronicReceiptDialog = () => {
  clearElectronicReceiptConfirmCountdownTimer()
  electronicReceiptDialog.submitting = false
  electronicReceiptDialog.confirmCountdownSeconds = 0
  electronicReceiptDialog.inlineError = ''
  electronicReceiptDialog.fieldErrors = {}
  electronicReceiptDialog.distributionId = undefined
  electronicReceiptDialog.recipientId = undefined
  electronicReceiptDialog.form.password = ''
  electronicReceiptDialog.passwordFocused = false
  electronicReceiptDialog.form.comment = ''
}

const clearElectronicReceiptConfirmCountdownTimer = () => {
  if (electronicReceiptConfirmCountdownTimer === undefined) {
    return
  }
  window.clearInterval(electronicReceiptConfirmCountdownTimer)
  electronicReceiptConfirmCountdownTimer = undefined
}

const startElectronicReceiptConfirmCountdown = () => {
  clearElectronicReceiptConfirmCountdownTimer()
  electronicReceiptDialog.confirmCountdownSeconds = ELECTRONIC_RECEIPT_CONFIRM_COUNTDOWN_SECONDS
  electronicReceiptConfirmCountdownTimer = window.setInterval(() => {
    electronicReceiptDialog.confirmCountdownSeconds = Math.max(
      electronicReceiptDialog.confirmCountdownSeconds - 1,
      0
    )
    if (electronicReceiptDialog.confirmCountdownSeconds === 0) {
      clearElectronicReceiptConfirmCountdownTimer()
    }
  }, 1000)
}

const openElectronicReceiptDialog = (distribution: ControlledFileDistributionStatusVO) => {
  const recipient = getCurrentElectronicReceiptRecipient(distribution)
  if (!recipient?.id) {
    message.warning('当前用户没有可签收的电子发放记录')
    return
  }
  resetElectronicReceiptDialog()
  electronicReceiptDialog.distributionId = distribution.id
  electronicReceiptDialog.recipientId = recipient.id
  electronicReceiptDialog.visible = true
  startElectronicReceiptConfirmCountdown()
}

const closeElectronicReceiptDialog = () => {
  electronicReceiptDialog.visible = false
  resetElectronicReceiptDialog()
}

const validateElectronicReceiptDialog = () => {
  const errors: Record<string, string> = {}
  if (!electronicReceiptDialog.form.password.trim()) {
    errors.password = '请输入所选签名方式的六位 PIN 码或密码'
  }
  electronicReceiptDialog.fieldErrors = errors
  electronicReceiptDialog.inlineError = Object.values(errors)[0] || ''
  return Object.keys(errors).length === 0
}

const submitElectronicReceiptDialog = async () => {
  if (
    !electronicReceiptDialog.distributionId ||
    !electronicReceiptDialog.recipientId ||
    isElectronicReceiptConfirmDisabled.value ||
    !validateElectronicReceiptDialog()
  ) {
    return
  }
  electronicReceiptDialog.submitting = true
  electronicReceiptDialog.inlineError = ''
  electronicReceiptLoadingRecipientId.value = electronicReceiptDialog.recipientId
  try {
    await acknowledgeElectronicDistribution(
      controlledFileId.value,
      electronicReceiptDialog.distributionId,
      electronicReceiptDialog.recipientId,
      {
        ...receiptFields.capture(), password: electronicReceiptDialog.form.password,
        comment: electronicReceiptDialog.form.comment.trim()
      }
    )
    message.success('电子发放签收已提交')
    closeElectronicReceiptDialog()
    await reloadAll()
  } catch (error) {
    if (isControlledFileTaskPasswordInvalidError(error)) {
      electronicReceiptDialog.fieldErrors = {
        password: DCC_APPROVAL_WRONG_PASSWORD_MESSAGE
      }
    }
    electronicReceiptDialog.inlineError = resolveDccApprovalSignatureErrorMessage(
      error,
      '电子发放签收失败，请查看错误提示后重试。'
    )
  } finally {
    electronicReceiptDialog.submitting = false
    electronicReceiptLoadingRecipientId.value = undefined
  }
}

onUnmounted(() => {
  clearElectronicReceiptConfirmCountdownTimer()
})

const buildDistributionReceiptRows = () => {
  return distributionReceiptRows.value.map((record) => ({
    fileNumber: record.fileNumber || '-',
    versionNo: record.versionNo || '-',
    fileName: record.fileName || '-',
    issuer: record.issuerName || '-',
    recipients: record.recipientNames?.length ? record.recipientNames.join('、') : '-',
    issuedAt: formatControlledFileDateTime(record.issuedAt),
    recoveredBy: record.recovererName || '-',
    recoveredAt: formatControlledFileDateTime(record.recoveredAt)
  }))
}

const escapeCsvCell = (value: unknown) => {
  const text = String(value ?? '')
  return `"${text.replace(/"/g, '""')}"`
}

const handleExportDistributionReceipts = () => {
  if (fileDetail.value?.canEditFile !== true) {
    message.warning('当前账号未获本文件编辑授权，不能导出回执')
    return
  }
  const rows = buildDistributionReceiptRows()
  if (!rows.length) {
    message.warning('当前版本暂无可导出的发放回执')
    return
  }
  const headers = [
    '文件编号',
    '版本',
    '名称',
    '发放人',
    '接收人',
    '发放日期',
    '回收人',
    '回收日期'
  ]
  const csvRows = [
    headers,
    ...rows.map((row) => [
      row.fileNumber,
      row.versionNo,
      row.fileName,
      row.issuer,
      row.recipients,
      row.issuedAt,
      row.recoveredBy,
      row.recoveredAt
    ])
  ]
  const csv = csvRows.map((row) => row.map(escapeCsvCell).join(',')).join('\r\n')
  downloadByData(
    csv,
    `DCC发放回执-${fileDetail.value?.fileNumber || controlledFileId.value}.csv`,
    'text/csv;charset=utf-8',
    '\ufeff'
  )
}

const escapeReceiptHtml = (value: unknown) =>
  String(value ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;')

const buildDistributionReceiptPrintHtml = () => {
  const rows = buildDistributionReceiptRows()
  const bodyRows = rows
    .map(
      (row) => `<tr>
        <td>${escapeReceiptHtml(row.fileNumber)}</td>
        <td>${escapeReceiptHtml(getDccVersionDisplayText(row.versionNo))}</td>
        <td>${escapeReceiptHtml(row.fileName)}</td>
        <td>${escapeReceiptHtml(row.issuer)}</td>
        <td>${escapeReceiptHtml(row.recipients)}</td>
        <td>${escapeReceiptHtml(row.issuedAt)}</td>
        <td>${escapeReceiptHtml(row.recoveredBy)}</td>
        <td>${escapeReceiptHtml(row.recoveredAt)}</td>
      </tr>`
    )
    .join('')
  return `<!doctype html>
<html>
<head>
  <meta charset="utf-8" />
  <title>DCC发放回执</title>
  <style>
    body { font-family: "Microsoft YaHei"; color: #1f2329; margin: 24px; }
    h1 { font-size: 20px; margin: 0 0 16px; }
    table { border-collapse: collapse; width: 100%; font-size: 12px; }
    th, td { border: 1px solid #333; padding: 6px 8px; text-align: left; vertical-align: top; }
    th { background: #f3f4f6; }
  </style>
</head>
<body>
  <h1>DCC发放回执</h1>
  <table>
    <thead>
      <tr>
        <th>文件编号</th>
        <th>版本</th>
        <th>名称</th>
        <th>发放人</th>
        <th>接收人</th>
        <th>发放日期</th>
        <th>回收人</th>
        <th>回收日期</th>
      </tr>
    </thead>
    <tbody>${bodyRows}</tbody>
  </table>
</body>
</html>`
}

const handlePrintDistributionReceipts = () => {
  if (fileDetail.value?.canEditFile !== true) {
    message.warning('当前账号未获本文件编辑授权，不能打印回执')
    return
  }
  if (!distributionReceiptRows.value.length) {
    message.warning('当前版本暂无可打印的发放回执')
    return
  }
  const printWindow = window.open('', '_blank')
  if (!printWindow) {
    message.error('打印窗口打开失败，请检查浏览器弹窗拦截设置。')
    return
  }
  printWindow.document.open()
  printWindow.document.write(buildDistributionReceiptPrintHtml())
  printWindow.document.close()
  printWindow.focus()
  printWindow.print()
}

const resetControlledPrintDialog = () => {
  controlledPrintDialog.inlineError = ''
  controlledPrintDialog.fieldErrors = {}
  controlledPrintDialog.form.purpose = ''
  controlledPrintDialog.form.copies = 1
  controlledPrintDialog.form.receivingDepartment = ''
  controlledPrintDialog.form.useLocation = ''
}

const openControlledPrintDialog = () => {
  if (!ensureDetailActionAllowed('PRINT', '受控打印')) {
    return
  }
  if (!controlledPrintAllowed.value) {
    message.error('当前用户没有受控打印权限，或该文件不是当前受控版本。')
    return
  }
  if (!controlledPrintDialog.form.receivingDepartment) {
    const currentDeptId = Number(userStore.getUser.deptId || 0)
    controlledPrintDialog.form.receivingDepartment = deptNameMap.value.get(currentDeptId) || ''
  }
  controlledPrintDialog.visible = true
  controlledPrintDialog.inlineError = ''
  controlledPrintDialog.fieldErrors = {}
}

const closeControlledPrintDialog = () => {
  controlledPrintDialog.visible = false
  resetControlledPrintDialog()
}

const validateControlledPrintForm = (): ControlledFilePrintCreateReqVO | null => {
  const form = controlledPrintDialog.form
  const errors: Record<string, string> = {}
  const purpose = form.purpose.trim()
  const copies = Number(form.copies)
  const receivingDepartment = form.receivingDepartment.trim()
  const useLocation = form.useLocation.trim()
  if (!purpose) {
    errors.purpose = '请输入打印用途'
  }
  if (!Number.isFinite(copies) || copies <= 0) {
    errors.copies = '请输入大于 0 的打印份数'
  }
  if (!receivingDepartment) {
    errors.receivingDepartment = '请输入接收部门'
  }
  if (!useLocation) {
    errors.useLocation = '请输入使用位置'
  }
  controlledPrintDialog.fieldErrors = errors
  controlledPrintDialog.inlineError = Object.values(errors)[0] || ''
  if (controlledPrintDialog.inlineError) {
    return null
  }
  return { purpose, copies, receivingDepartment, useLocation }
}

const enhanceControlledPrintHtml = (html: string, record: ControlledFilePrintRecordVO) => {
  if (html.includes('副本编号') && html.includes('直接受控打印')) {
    return html
  }
  const copyNumberText = escapeReceiptHtml(formatControlledPrintCopyNumberList(record))
  const policyText = '直接受控打印（当前文件类别无需打印审批）'
  const insertRows = `
                      <tr><th>副本编号</th><td>${copyNumberText}</td></tr>
                      <tr><th>审批策略</th><td>${escapeReceiptHtml(policyText)}</td></tr>`
  if (html.includes('<tr><th>打印用途</th>')) {
    return html.replace('<tr><th>打印用途</th>', `${insertRows}
                      <tr><th>打印用途</th>`)
  }
  return html.replace('</tbody>', `${insertRows}
                    </tbody>`)
}

const submitControlledPrint = async () => {
  const data = validateControlledPrintForm()
  if (!data) {
    return
  }
  const printWindow = window.open('', '_blank')
  if (!printWindow) {
    message.error('受控打印窗口打开失败，请检查浏览器弹窗拦截设置。')
    return
  }
  controlledPrintDialog.submitting = true
  controlledPrintDialog.inlineError = ''
  try {
    const record = await createControlledFilePrintRecord(controlledFileId.value, data)
    const printHtml = await getControlledFilePrintHtml(controlledFileId.value, record.id)
    printWindow.document.open()
    printWindow.document.write(enhanceControlledPrintHtml(printHtml.html, record))
    printWindow.document.close()
    printWindow.focus()
    printWindow.print()
    controlledPrintDialog.visible = false
    resetControlledPrintDialog()
    await loadControlledPrintRecords()
    latestControlledPrintRecordId.value = record.id
    controlledPrintResultDialog.record = record
    controlledPrintResultDialog.visible = true
    await focusControlledPrintRecord(record.id, true)
    message.success('受控打印记录已生成：' + record.printNo)
  } catch (error) {
    printWindow.close()
    controlledPrintDialog.inlineError = resolveReadSideErrorMessage(
      error,
      '受控打印失败，请查看后端错误后重试。'
    )
    message.error(controlledPrintDialog.inlineError)
  } finally {
    controlledPrintDialog.submitting = false
  }
}

const openControlledPrintDialogFromRoute = async () => {
  if (String(route.query.controlledPrint || '') !== '1') {
    return
  }
  const autoOpenKey = controlledFileId.value + ':' + route.fullPath
  if (controlledPrintAutoOpenKey.value === autoOpenKey) {
    return
  }
  controlledPrintAutoOpenKey.value = autoOpenKey
  openControlledPrintDialog()
}

const getProcessInstanceId = () => String(fileDetail.value?.processInstanceId || '')

const buildProcessPrintHtml = (printData: unknown) => {
  const file = fileDetail.value
  if (!printData || typeof printData !== 'object' || Array.isArray(printData)) {
    throw new Error('流程打印资料格式错误：应为流程资料对象。')
  }
  const data = printData as Record<string, unknown>
  if (!data.processInstance || typeof data.processInstance !== 'object' || Array.isArray(data.processInstance) || !Array.isArray(data.tasks)) {
    throw new Error('流程打印资料格式错误：缺少流程实例或审批任务列表。')
  }
  const evidence = readBusinessEvidence(JSON.stringify(printData))
  if (evidence.error) throw new Error(evidence.error)
  const printLabels: Record<string, string> = {
    processInstance: '流程实例资料', printTemplateEnable: '启用自定义打印模板',
    printTemplateHtml: '自定义打印模板内容', tasks: '审批任务', signPicUrl: '签名图片地址',
    description: '任务说明', formVariables: '提交的表单值', startUser: '发起人',
    processDefinition: '流程定义', processDefinitionId: '流程定义编号',
    category: '流程分类编号', categoryName: '流程分类名称', summary: '流程摘要',
    startTime: '发起时间', endTime: '结束时间', durationInMillis: '持续时间（毫秒）',
    businessObjectId: '业务对象编号', assigneeUser: '任务办理人'
  }
  // BpmProcessInstanceStatusEnum：仅转换流程实例状态，不影响其他业务状态。
  const processStatusLabels: Record<string, string> = { '1': '审批中', '2': '审批通过', '3': '审批不通过', '4': '已取消' }
  const processRows = evidence.rows.map((row) => {
    const label = row.label.replace(/未标注字段（([^）]+)）/g, (original, key) => printLabels[key] || original)
    const value = row.key === JSON.stringify(['processInstance', 'status'])
      ? processStatusLabels[String((data.processInstance as Record<string, unknown>).status)] || `未知流程状态（${String((data.processInstance as Record<string, unknown>).status)}）`
      : row.value
    return `<tr><th>${escapeReceiptHtml(label)}</th><td>${escapeReceiptHtml(value)}</td></tr>`
  }).join('')
  return `<!doctype html>
<html>
<head>
  <meta charset="utf-8" />
  <title>DCC流程打印</title>
  <style>
    body { font-family: "Microsoft YaHei"; color: #1f2329; margin: 24px; }
    h1 { font-size: 20px; margin: 0 0 16px; }
    table { border-collapse: collapse; width: 100%; font-size: 13px; margin-bottom: 18px; }
    th, td { border: 1px solid #333; padding: 7px 9px; text-align: left; vertical-align: top; }
    th { width: 130px; background: #f3f4f6; }
    td { white-space: pre-wrap; overflow-wrap: anywhere; }
    tr { break-inside: avoid; }
  </style>
</head>
<body>
  <h1>DCC流程打印</h1>
  <table>
    <tbody>
      <tr><th>文件编号</th><td>${escapeReceiptHtml(file?.fileNumber || '-')}</td></tr>
      <tr><th>文件名称</th><td>${escapeReceiptHtml(file?.fileName || file?.title || '-')}</td></tr>
      <tr><th>版本</th><td>${escapeReceiptHtml(getDccVersionDisplayText(file?.versionNo))}</td></tr>
      <tr><th>产品编号</th><td>${escapeReceiptHtml(file?.productCode || '-')}</td></tr>
      <tr><th>流程实例</th><td>${escapeReceiptHtml(file?.processInstanceId || '-')}</td></tr>
    </tbody>
  </table>
  <h2>流程资料与审批节点明细</h2>
  <table><thead><tr><th>资料项目</th><th>记录内容</th></tr></thead><tbody>${processRows}</tbody></table>
</body>
</html>`
}

const loadProcessPrintData = async () => {
  const processInstanceId = getProcessInstanceId()
  if (!processInstanceId) {
    throw new Error('当前文件没有关联流程实例，无法读取审批履历。')
  }
  return await ProcessInstanceApi.getProcessInstancePrintData(processInstanceId)
}

const handlePrintProcess = async () => {
  if (!approvalHistoryPrintAllowed.value) {
    message.warning('当前文件未授权打印审批履历。')
    return
  }
  processPrintLoading.value = true
  const printWindow = window.open('', '_blank')
  if (!printWindow) {
    message.error('流程打印窗口打开失败，请检查浏览器弹窗拦截设置。')
    processPrintLoading.value = false
    return
  }
  try {
    const customTemplate = activeApprovalPrintTemplate.value?.active
      ? await getControlledFileApprovalPrintHtml(controlledFileId.value)
      : null
    const printData = customTemplate ? null : await loadProcessPrintData()
    printWindow.document.open()
    printWindow.document.write(customTemplate?.html || buildProcessPrintHtml(printData))
    printWindow.document.close()
    printWindow.focus()
    printWindow.print()
  } catch (error) {
    printWindow.close()
    message.error(resolveReadSideErrorMessage(error, '流程打印失败，请查看错误提示后重试。'))
  } finally {
    processPrintLoading.value = false
  }
}

const handleExportProcessWord = async () => {
  if (!approvalHistoryExportAllowed.value) {
    message.warning('当前文件未授权导出审批履历。')
    return
  }
  processExportLoading.value = true
  try {
    if (activeApprovalPrintTemplate.value?.active) {
      const word = await exportControlledFileApprovalWord(controlledFileId.value)
      downloadByData(
        word,
        `DCC流程-${fileDetail.value?.fileNumber || controlledFileId.value}.docx`,
        'application/vnd.openxmlformats-officedocument.wordprocessingml.document'
      )
      return
    }
    const printData = await loadProcessPrintData()
    downloadByData(
      buildProcessPrintHtml(printData),
      `DCC流程-${fileDetail.value?.fileNumber || controlledFileId.value}.doc`,
      'application/msword;charset=utf-8',
      '\ufeff'
    )
  } catch (error) {
    message.error(resolveReadSideErrorMessage(error, '流程导出 Word 失败，请查看错误提示后重试。'))
  } finally {
    processExportLoading.value = false
  }
}

const handleDownloadCheckoutWord = async () => {
  if (controlledDownloadLoading.value || !checkoutDownloadAllowed.value) return
  controlledDownloadLoading.value = true
  const id = controlledFileId.value
  try {
    if (!await confirmControlledFileDownload()) return
    if (!checkoutDownloadAllowed.value || id !== controlledFileId.value) throw new Error('文件或检出状态已变化，请刷新详情')
    const result = await downloadCheckedOutFileWithName(id)
    if (!checkoutDownloadAllowed.value || id !== controlledFileId.value) throw new Error('下载期间文件或检出状态已变化，请刷新详情')
    downloadByData(result.blob, result.fileName, result.blob.type)
  } catch (error) {
    message.error(resolveReadSideErrorMessage(error, '检出 Word 下载失败'))
  } finally { controlledDownloadLoading.value = false }
}

const handleDownloadControlledBody = async () => {
  if (controlledDownloadLoading.value) return
  if (checkoutDownloadAllowed.value) {
    await handleDownloadCheckoutWord()
    return
  }
  if (!controlledDownloadAllowed.value) {
    message.warning('当前账号未获本文件正文下载授权')
    return
  }
  if (!ensureDetailActionAllowed('DOWNLOAD', '下载正文')) return
  controlledDownloadLoading.value = true
  try {
    await triggerControlledFileDownload(controlledFileId.value)
  } catch (error) {
    message.error(resolveReadSideErrorMessage(error, '正文下载失败，请查看错误提示后重试。'))
  } finally {
    controlledDownloadLoading.value = false
  }
}

const handleDetailMoreCommand = (command: string) => {
  switch (command) {
    case 'download-body':
      void handleDownloadControlledBody()
      return
    case 'bpm-detail':
      openBpmDetail()
      return
    case 'edit-metadata':
      openMetadataDialog()
      return
    case 'inspect-lifecycle-projection':
      openLifecycleProjectionRepair()
      return
    case 'print-process':
      void handlePrintProcess()
      return
    case 'export-process-word':
      void handleExportProcessWord()
      return
    default:
      throw new Error(`未支持的详情更多操作：${command}`)
  }
}

const handleDetailDangerCommand = (command: string) => {
  switch (command) {
    case 'delete-withdrawn-flow':
      void handleDeleteWithdrawnFlow()
      return
    case 'resubmit-withdrawn-flow':
      void handleResubmitWithdrawnFlow()
      return
    case 'retry-stamp':
      void handleRetryStamp()
      return
    case 'obsolete':
      openObsoleteDialog()
      return
    default:
      throw new Error(`未支持的详情风险操作：${command}`)
  }
}

watch(() => [fileDetail.value?.id, route.query.operation, canSubmitObsoleteAction.value], () => {
  if (route.query.operation === 'obsolete' && fileDetail.value && canSubmitObsoleteAction.value && !obsoleteDialog.visible) {
    openObsoleteDialog()
  }
})

const openActionDialog = (mode: DccApprovalActionMode) => {
  if (!ensureCurrentDetailContext()) return
  if(isDelayedEffectiveTask.value){message.error('请在本轮延迟生效确认任务选择生效时间并电子签名');return}
  if (mode === 'approve' && isSignoffTask.value && !signoffReadyForReview.value) {
    message.error('请先由部门负责人签名指派，再由实际会签人独立签名。')
    return
  }
  actionDialogGeneration++
  actionDialog.visible = true
  actionDialog.mode = mode
  actionDialog.submitting = false
  actionDialog.inlineError = ''
  actionDialog.fieldErrors = {}
  actionDialog.form.password = ''
  actionDialog.passwordFocused = false
  actionDialog.form.reason = ''
  resetFourthNodeUploads()
  resetTaskActionReadiness()
  if (mode === 'approve' && !isExternalReviewProcess.value) {
    if (isFourthNodeApprovalTask.value) {
      void loadDocControlDirectoryTree()
    }
    void refreshTaskActionReadiness()
  }
}

const closeActionDialog = async (submitted: boolean | MouseEvent = false) => {
  const generation = actionDialogGeneration, context = actionDialogContextKey.value
  if (submitted !== true && !(await cleanupFourthNodeUploadSessions())) {
    return false
  }
  if (generation !== actionDialogGeneration || context !== actionDialogContextKey.value) return false
  actionDialogGeneration++
  actionDialog.visible = false
  actionDialog.submitting = false
  actionDialog.inlineError = ''
  actionDialog.fieldErrors = {}
  actionDialog.form.password = ''
  actionDialog.passwordFocused = false
  actionDialog.form.reason = ''
  resetFourthNodeUploads()
  resetTaskActionReadiness()
  return true
}

const buildActionSuccessMessage = (
  mode: DccApprovalActionMode,
  response: Awaited<ReturnType<typeof submitDccApprovalAction>>['response'],
  taskDefinitionKey?: string
) => {
  const actionText = mode === 'approve' ? '本次审批已通过并签名' : '本次任务已驳回并签名'
  if (!response) return actionText
  if (taskDefinitionKey === 'MATRIX_APPROVAL') {
    if (mode === 'approve' && response.nextStatus === 'PENDING_MATRIX_APPROVAL') {
      return `${actionText}；等待其他批准人完成批准。`
    }
    if (mode === 'approve' && response.nextStatus === 'PENDING_DOC_CONTROL_REVIEW') {
      return `${actionText}；下一节点：文控审核`
    }
    if (mode === 'reject' && response.nextStatus === 'REJECTED') {
      return `${actionText}；本轮审批结束，保留正文、意见和签名记录。申请人修改后重新提交，开启新一轮审批。`
    }
  }
  const status = getDccControlledFileStatusLabel(response.nextStatus as DccControlledFileStatus)
  return `${actionText}；当前状态：${status}`
}

const readActionDialogRequest = () => ({
  generation: actionDialogGeneration,
  contextKey: actionDialogContextKey.value,
  fileId: controlledFileId.value,
  taskId: String(approvalTodoTask.value?.id || ''),
  taskDefinitionKey: approvalTodoTask.value?.taskDefinitionKey,
  processInstanceId: approvalProcessInstanceId.value,
  action: actionDialog.mode,
  fileNumber: fileDetail.value?.fileNumber || '',
  title: fileDetail.value?.title || '',
  versionNo: fileDetail.value?.versionNo || '',
  external: isExternalReviewProcess.value,
  collectFourthNodeFiles: shouldCollectFourthNodeFiles.value,
  form: {
    password: actionDialog.form.password,
    signatureFields: actionFields.capture(),
    reason: actionDialog.form.reason,
    sessionId: fourthNodeUpload.stampedPdf?.sessionId,
    stampedPdfUploadTicket: fourthNodeUpload.stampedPdf?.uploadTicket,
    confirmedDirectoryId: fourthNodeUpload.confirmedDirectoryId,
    selectedDistributionScopes: fourthNodeUpload.selectedDistributionScopes.map(scope => ({ ...scope }))
  },
  externalForm: {
    reviewConclusion: externalReviewAction.reviewConclusion || undefined,
    conclusionComment: externalReviewAction.conclusionComment?.trim() || undefined,
    sessionId: externalReviewAction.outputFile?.sessionId,
    outputUploadTicket: externalReviewAction.outputFile?.uploadTicket
  }
})
const actionDialogRequestIsCurrent = (request: ReturnType<typeof readActionDialogRequest>) => actionDialog.visible
  && request.generation === actionDialogGeneration && request.contextKey === actionDialogContextKey.value
  && isCurrentDetailLoad(detailLoadSequence, controlledFileId.value, route.fullPath)

const returnToCompletedTaskInbox = async (): Promise<boolean> => {
  if (route.query?.handling !== 'approval' || route.query?.from !== 'approval-center') return false
  useApprovalTodoBadgeStoreWithOut().invalidateTaskLists()
  await router.push({ path: '/approval-center/todo' })
  return true
}
const handleSignoffAssignmentSaved = async () => {
  // 先撤销旧详情读取身份，避免清空待办时子组件将旧任务改为历史上下文并重新请求。
  detailLoadSequence++
  workingBrowserLoadedContext.value = undefined
  fileDetail.value = undefined
  // 指派已改变任务办理人，返回待办或重读前不能用旧任务触发实际会签校验。
  approvalTodoTask.value = null
  signoffAssignmentState.value = undefined
  message.success('指派签名已保存，实际会签人仍需独立签名')
  if (!await returnToCompletedTaskInbox()) await reloadAll()
}

const submitActionDialog = async () => {
  if (actionDialog.submitting || !actionDialog.visible) return
  if (!approvalTodoTask.value?.id) {
    return
  }
  const request = readActionDialogRequest()
  const errors = validateDccApprovalActionForm(request.action, request.form)
  if (Object.keys(errors).length) {
    actionDialog.fieldErrors = { ...errors }
    actionDialog.inlineError = Object.values(errors)[0] || ''
    return
  }
  const fingerprint = JSON.stringify([request.form, request.externalForm, request.external, request.collectFourthNodeFiles])
  const isClickedForm = () => {
    if (!actionDialogRequestIsCurrent(request)) return false
    const current = readActionDialogRequest()
    return fingerprint === JSON.stringify([current.form, current.externalForm, current.external, current.collectFourthNodeFiles])
  }
  let signatureSent = false, signatureSucceeded = false, resumingReading = false
  const originalRecord = `原记录《${[request.fileNumber, request.title, request.versionNo ? getDccVersionDisplayText(request.versionNo) : ''].filter(Boolean).join(' · ') || '文件展示信息未记录'}》`
  actionDialog.submitting = true
  actionDialog.inlineError = ''
  actionDialog.fieldErrors = {}
  try {
    if (!validateExternalReviewConclusion()) {
      return
    }
    if (request.external) {
      if (!request.form.password.trim()) {
        actionDialog.fieldErrors = { password: DCC_APPROVAL_WRONG_PASSWORD_MESSAGE }
        actionDialog.inlineError = '请输入所选签名方式的六位 PIN 码或密码'
        return
      }
      if (!isClickedForm()) throw new Error('签名任务或填写内容已变化，请重新提交确认')
      if (request.action === 'approve') {
        signatureSent = true
        await approveExternalFileReviewTask(request.fileId, {
          taskId: request.taskId,
          ...request.form.signatureFields, password: request.form.password,
          reason: request.form.reason?.trim() || undefined,
          ...request.externalForm
        })
      } else {
        if (!request.form.reason.trim()) {
          actionDialog.fieldErrors = { reason: '请输入驳回原因' }
          actionDialog.inlineError = '请输入驳回原因'
          return
        }
        signatureSent = true
        await rejectExternalFileReviewTask(request.fileId, {
          taskId: request.taskId,
          ...request.form.signatureFields, password: request.form.password,
          reason: request.form.reason.trim()
        })
      }
      signatureSucceeded = true
      if (!actionDialogRequestIsCurrent(request)) { message.success(`${originalRecord}已签名提交，请到原记录核对；当前弹框已保留。`); return }
      message.success(request.action === 'approve' ? '外来文件评审已签名通过' : '外来文件评审已驳回')
      const closed = await closeActionDialog(true)
      if (closed && actionDialogGeneration === request.generation + 1 && actionDialogContextKey.value === request.contextKey) await reloadAll()
      return
    }
    const readinessReady = request.action === 'approve' ? await refreshTaskActionReadiness() : true
    if (!actionDialogRequestIsCurrent(request)) return
    if (!isClickedForm()) throw new Error('批准文件、任务、意见已变化，请重新确认')
    if (
      request.collectFourthNodeFiles &&
      request.action === 'approve' &&
      !request.form.selectedDistributionScopes.length
    ) {
      actionDialog.fieldErrors = {
        selectedDistributionScopes: '请选择文件下发范围'
      }
      actionDialog.inlineError = '请选择文件下发范围'
      return
    }
    if (request.action === 'approve' && (readinessReady !== true || !taskActionReadiness.ready)) {
      applyTaskActionReadinessFieldErrors()
      actionDialog.inlineError =
        taskActionReadiness.error ||
        taskActionReadiness.blockers.map((blocker) => blocker.message).join('；') ||
        '当前审批条件尚未就绪'
      return
    }
    const readingViewer = approvalBodyViewerRef.value
    await readingViewer?.pauseReading()
    if (!isClickedForm() || readingViewer !== approvalBodyViewerRef.value) {
      throw new Error('批准文件、任务、意见已变化，请重新确认')
    }
    signatureSent = true
    const result = await submitDccApprovalAction({ fileId: request.fileId, action: request.action, form: request.form, taskId: request.taskId })
    signatureSucceeded = result.success
    if (!actionDialogRequestIsCurrent(request)) {
      if (result.success) message.success(`${originalRecord}已签名提交，请到原记录核对；当前弹框已保留。`)
      else message.warning(`${originalRecord}的签名请求未确认成功，请到原记录核对结果；当前弹框已保留。`)
      return
    }
    if (!result.success) {
      if (result.field) {
        actionDialog.fieldErrors = {
          [result.field]: result.inlineError || ''
        }
      }
      actionDialog.inlineError = result.resultUnconfirmed
        ? `${result.inlineError || ''} 签名结果未确认，请到原记录核对，勿重复签名。`.trim()
        : result.inlineError || ''
      if (isClickedForm() && readingViewer === approvalBodyViewerRef.value) {
        resumingReading = true
        await readingViewer?.resumeReading()
      }
      return
    }
    message.success(buildActionSuccessMessage(request.action, result.response, request.taskDefinitionKey))
    const closed = await closeActionDialog(true)
    if (closed && actionDialogGeneration === request.generation + 1 && actionDialogContextKey.value === request.contextKey) {
      if (!await returnToCompletedTaskInbox()) await reloadAll()
    }
  } catch (error) {
    if (signatureSucceeded) {
      message.error(`${originalRecord}签名已提交，但详情刷新失败，请到原记录核对。`)
      return
    }
    if (!actionDialogRequestIsCurrent(request)) {
      if (signatureSent) message.warning(`${originalRecord}的签名请求未确认成功，请到原记录核对结果；当前弹框已保留。`)
      return
    }
    if (resumingReading) {
      message.error(`正文阅读恢复失败：${resolveReadSideErrorMessage(error, '请查看正文阅读错误提示')}`)
      return
    }
    if (signatureSent) message.warning(`${originalRecord}的签名结果未确认，请到原记录核对后再操作。`)
    if (isControlledFileTaskPasswordInvalidError(error)) {
      actionDialog.fieldErrors = {
        password: DCC_APPROVAL_WRONG_PASSWORD_MESSAGE
      }
    }
    actionDialog.inlineError = resolveDccApprovalSignatureErrorMessage(
      error,
      '签名提交失败，请查看错误提示后重试。'
    )
  } finally {
    if (actionDialogRequestIsCurrent(request)) actionDialog.submitting = false
  }
}

const resetTaskActionDialogForm = () => {
  taskActionDialog.submitting = false
  taskActionDialog.inlineError = ''
  taskActionDialog.fieldErrors = {}
  taskActionDialog.form.password = ''
  taskActionDialog.passwordFocused = false
  taskActionDialog.form.reason = ''
  taskActionDialog.form.targetTaskDefinitionKey = ''
  taskActionDialog.form.assigneeUserId = undefined
  taskActionDialog.form.userIds = []
  taskActionDialog.form.signType = 'after'
}

const openTaskActionDialog = (mode: DccTaskActionMode) => {
  if (!isExternalReviewProcess.value) {
    message.error('普通受控文件已停用退回、转办和加签，请使用批准或驳回。')
    return
  }
  if (!approvalTodoTask.value?.id) {
    return
  }
  if (mode === 'return' && returnTargetOptions.value.length === 0) {
    message.warning('当前任务没有可回退的上一节点')
    return
  }
  resetTaskActionDialogForm()
  taskActionDialog.mode = mode
  taskActionDialog.form.targetTaskDefinitionKey = returnTargetOptions.value[0]?.value || ''
  taskActionDialog.visible = true
}

const closeTaskActionDialog = () => {
  taskActionDialog.visible = false
  resetTaskActionDialogForm()
}

const validateTaskActionDialog = () => {
  const errors: Record<string, string> = {}
  const password = taskActionDialog.form.password.trim()
  const reason = taskActionDialog.form.reason.trim()
  if (!password) {
    errors.password = '请输入所选签名方式的六位 PIN 码或密码'
  }
  if (!reason) {
    errors.reason = '请输入处理意见'
  }
  if (taskActionDialog.mode === 'return' && !taskActionDialog.form.targetTaskDefinitionKey) {
    errors.targetTaskDefinitionKey = '请选择回退节点'
  }
  if (taskActionDialog.mode === 'transfer' && !taskActionDialog.form.assigneeUserId) {
    errors.assigneeUserId = '请选择转办人'
  }
  if (
    taskActionDialog.mode === 'sign' &&
    (!Array.isArray(taskActionDialog.form.userIds) || taskActionDialog.form.userIds.length === 0)
  ) {
    errors.userIds = '请选择加签人'
  }
  taskActionDialog.fieldErrors = errors
  taskActionDialog.inlineError = Object.values(errors)[0] || ''
  return Object.keys(errors).length === 0
}

const submitTaskActionDialog = async () => {
  if (!isExternalReviewProcess.value) {
    message.error('普通受控文件已停用退回、转办和加签，请使用批准或驳回。')
    return
  }
  const taskId = String(approvalTodoTask.value?.id || '')
  if (!taskId || !validateTaskActionDialog()) {
    return
  }
  taskActionDialog.submitting = true
  taskActionDialog.inlineError = ''
  try {
    const password = taskActionDialog.form.password
    const reason = taskActionDialog.form.reason.trim()
    if (taskActionDialog.mode === 'return') {
      await returnExternalFileReviewTask(controlledFileId.value, {
        taskId,
        targetTaskDefinitionKey: taskActionDialog.form.targetTaskDefinitionKey,
        ...taskFields.capture(), password,
        reason
      })
    } else if (taskActionDialog.mode === 'transfer') {
      await transferExternalFileReviewTask(controlledFileId.value, {
        taskId,
        assigneeUserId: taskActionDialog.form.assigneeUserId as number,
        ...taskFields.capture(), password,
        reason
      })
    } else {
      await createExternalFileReviewSignTask(controlledFileId.value, {
        taskId,
        userIds: taskActionDialog.form.userIds,
        type: taskActionDialog.form.signType,
        ...taskFields.capture(), password,
        reason
      })
    }
    message.success('操作成功')
    closeTaskActionDialog()
    await reloadAll()
  } catch (error) {
    if (isControlledFileTaskPasswordInvalidError(error)) {
      taskActionDialog.fieldErrors = {
        password: DCC_APPROVAL_WRONG_PASSWORD_MESSAGE
      }
    }
    taskActionDialog.inlineError = resolveDccApprovalSignatureErrorMessage(
      error,
      '流程动作提交失败，请查看错误提示后重试。'
    )
  } finally {
    taskActionDialog.submitting = false
  }
}

onBeforeRouteLeave(async () => {
  if (!(await cleanupApplicantTrainingRecordUploadSession())) {
    return false
  }
  if (!(await cleanupFourthNodeUploadSessions())) {
    return false
  }
  return true
})

onBeforeUnmount(() => {
  detailLoadSequence++
  dccSignatureEvidenceRequestSequence++
  fileDetail.value = undefined
  workingBrowserLoadedContext.value = undefined
  clearControlledPrintRecordHighlightTimer()
  stopRelationApplicationContext()
  selectedRelationApplication.value = null
})

onMounted(() => {
  reloadAll()
})

watch(
  [
    () => fourthNodeUpload.stampedPdf?.uploadTicket,
    () => fourthNodeUpload.confirmedDirectoryId,
    () => fourthNodeUpload.selectedDistributionScopes
      .map((scope) => `${scope.departmentId}:${scope.distributionMedium}`)
      .join(',')
  ],
  () => {
    if (
      actionDialog.visible &&
      actionDialog.mode === 'approve' &&
      !isExternalReviewProcess.value
    ) {
      void refreshTaskActionReadiness()
    }
  }
)

watch(
  [currentUserId, approvalTaskList],
  () => {
    approvalTodoTask.value = findCurrentUserTodoTask(approvalTaskList.value)
  }
)

watch(
  () => [route.fullPath, String(currentUserId.value), String(getVisitTenantId() || getTenantId() || '')],
  () => {
    reloadAll()
  },
  { flush: 'sync' }
)

watch(
  () => [String(fileDetail.value?.id || ''), fileDetail.value?.processInstanceId || '', fileDetail.value?.versionNo || ''],
  () => {
    workflowDistributionVisible.value = false
    distributionReceiptReader.clear()
  },
  { flush: 'sync' }
)

watch(
  () => [String(fileDetail.value?.id || ''), fileDetail.value?.processInstanceId || ''],
  (current, previous) => {
    if (!previous?.[0] || (current[0] === previous[0] && current[1] === previous[1])) return
    const upload = applicantTrainingRecordDialog.file
    const sessionId = applicantTrainingRecordUploadSessionId.value
    applicantTrainingRecordDialog.visible = false
    applicantTrainingRecordDialog.submitting = false
    resetApplicantTrainingRecordDialog()
    if (upload?.uploadTicket) {
      void cleanupControlledFileUploadTicket(sessionId, upload.uploadTicket, upload.requestId).catch((error) => {
        message.error(resolveReadSideErrorMessage(error, '旧流程培训记录临时文件清理失败，请联系管理员处理。'))
      })
    }
  },
  { flush: 'sync' }
)

const listColumnFilterDefinitions0 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'stageDisplayName',
    label: '阶段',
    type: 'text',
    getValue: (row) => [row.stageDisplayName, row.stageMetaText].join(' ')
  },
  {
    key: 'candidateText',
    label: '候选摘要',
    type: 'text',
    getValue: (row) =>
      [row.candidateSourceLabel, row.candidateText, row.candidateSourceLabel].join(' ')
  },
  {
    key: 'approvalRequirementText',
    label: '审批要求',
    type: 'text',
    getValue: (row) =>
      [
        row.approvalStatusLabel,
        row.approveMethodLabel,
        row.approveRatioText,
        row.approvalProgressText,
        row.approvalHint
      ].join(' ')
  }
])

const listColumnFilterDefinitions1 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'versionNo',
    label: '版本',
    type: 'text',
    getValue: (row) => [getDccVersionDisplayText(row.versionNo)].join(' ')
  },
  {
    key: 'changeReasonText',
    label: '升版原因/变更说明',
    type: 'text',
    getValue: (row) => [getVersionChangeReasonText(row)].join(' ')
  },
  {
    key: 'distributionMedium',
    label: '发放方式',
    type: 'text',
    getValue: (row) => [getDistributionMediumLabel(row.distributionMedium)].join(' ')
  },
  {
    key: 'status',
    label: '状态',
    type: 'text',
    getValue: (row) => [getDetailStatusLabel(row.status)].join(' ')
  },
  {
    key: 'successorVersionSummary',
    label: '后继版本',
    type: 'text',
    getValue: (row) => [getSuccessorVersionSummary(row)].join(' ')
  }
])

const listColumnFilterDefinitions2 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'distributionSummaryText',
    label: '分发摘要',
    type: 'text',
    getValue: (row) =>
      [
        getDistributionStatusLabel(row.status, fileDetail.value),
        getDistributionMediumLabel(row.distributionMedium),
        getDistributionAckUserSummary(row, userNameMap.value),
        formatControlledFileDateTime(row.acknowledgedAt)
      ].join(' ')
  },
  {
    key: 'recoverySummaryText',
    label: '回收摘要',
    type: 'text',
    getValue: (row) =>
      [getDistributionRecoverUserSummary(row), formatControlledFileDateTime(row.recoveredAt)].join(
        ' '
      )
  }
])

const listColumnFilterDefinitions3 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'versionNo',
    label: '版本',
    type: 'text',
    getValue: (row) => [getDccVersionDisplayText(row.versionNo)].join(' ')
  },
  {
    key: 'approvalStatus',
    label: '审批/打印状态',
    type: 'text',
    getValue: (row) => [row.approvalStatusText].join(' ')
  }
])

const listColumnFilterDefinitions4 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'trainingSummaryText',
    label: '培训摘要',
    type: 'text',
    getValue: (row) =>
      [
        row.trainingSummary.statusLabel,
        row.trainingSummary.progressText,
        row.trainingSummary.eligibilityLabel,
        row.trainingSummary.departmentStatusLabel,
        row.trainingSummary.acknowledgedAtText
      ].join(' ')
  }
])
</script>

<style scoped>
.restart-upload-fields { margin: 0 0 12px; font-size: 14px; }
.restart-upload-fields > div { display: grid; grid-template-columns: 96px minmax(0, 1fr); gap: 12px; margin-bottom: 12px; align-items: baseline; }
.restart-upload-fields dt { text-align: right; color: var(--el-text-color-regular); }
.restart-upload-fields dd { min-width: 0; margin: 0; overflow-wrap: anywhere; }
.approval-file-overview-scroll { overflow-x: auto; }
.approval-file-overview { min-width: 900px; }
.approval-file-overview :deep(.el-descriptions__table) { table-layout: fixed; }
.approval-file-overview :deep(.el-descriptions__cell) { padding: 12px 16px; }
.dcc-detail-layout { display: contents; }
.dcc-review-layout {
  display: block;
  min-width: 0;
  --el-color-primary: #008f86;
  --el-color-primary-light-9: #e6f5f2;
}
.dcc-review-layout :deep(.dcc-detail-surface) {
  margin-top: 0;
  margin-bottom: 16px;
  border-radius: 10px;
}
/* ContentWrap 默认以行内 bodyStyle 设置内边距，办理页统一覆盖。 */
.dcc-review-layout :deep(.dcc-detail-surface > .el-card__body) { padding: 20px !important; }
.dcc-review-layout :deep(.dcc-detail-surface.signoff-current-task-panel > .el-card__body) { padding-block: 12px !important; }
.dcc-review-layout .detail-header-shell { align-items: center; gap: 20px; }
.dcc-review-layout .detail-file-name { font-size: 22px; font-weight: 700; }
.dcc-review-layout .detail-action-bar { min-width: 0; }
.dcc-review-layout :deep(.el-descriptions__title),
.dcc-review-layout :deep(.review-section .el-card__body > p.font-600),
.dcc-review-layout :deep(.review-section .mb-10px.font-600),
.dcc-review-layout [data-testid="dcc-approval-application-heading"] { font-size: 18px; }
.dcc-review-layout :deep(.el-descriptions__cell) { padding: 10px 14px; }
.dcc-review-layout :deep(.el-table__cell) { padding-top: 10px; padding-bottom: 10px; }
.dcc-review-layout :deep(.el-table th.el-table__cell) { font-size: 14px; }
@media (max-width: 767px) {
  .dcc-review-layout :deep(.dcc-detail-surface > .el-card__body) { padding: 12px !important; }
  .dcc-review-layout .detail-file-name { font-size: 18px; }
}

.review-section { min-width: 0; scroll-margin-top: 64px; }
.review-section :deep(.el-descriptions__cell) { overflow-wrap: anywhere; }
.review-section :deep(.el-descriptions__label) { white-space: nowrap; }

.dcc-detail-surface {
  --el-color-primary: #008f86;
  --el-color-primary-light-3: #4db1aa;
  --el-color-primary-light-5: #80c7c2;
  --el-color-primary-light-7: #b3ddd9;
  --el-color-primary-light-8: #cce9e7;
  --el-color-primary-light-9: #e6f5f2;
  --el-color-primary-dark-2: #00726b;
  min-width: 0;
  max-width: 100%;
  margin-top: 8px;
  margin-bottom: 8px;
  border-radius: 6px;
}

.dcc-detail-surface :deep(.el-card__body) {
  padding: 8px;
}

.dcc-detail-surface :deep(.el-empty) {
  padding: 12px 0;
}

.dcc-detail-surface :deep(.el-empty__image) {
  width: 48px;
}

.dcc-detail-surface :deep(.el-empty__description) {
  margin-top: 8px;
}

.dcc-detail-surface :deep(.el-table) {
  --el-table-header-bg-color: #f5f8f9;
  font-size: 13px;
}

.dcc-detail-surface :deep(.el-table__cell) {
  padding-top: 5px;
  padding-bottom: 5px;
}

.dcc-detail-surface :deep(.el-table th.el-table__cell) {
  font-size: 12px;
}

.dcc-detail-surface :deep(.el-button:not(.is-link):not(.is-text)) {
  min-height: 32px;
}

.dcc-detail-surface :deep(.el-input__wrapper),
.dcc-detail-surface :deep(.el-select__wrapper) {
  min-height: 32px;
}

.dcc-detail-surface :deep(.el-descriptions__body) {
  max-width: 100%;
  overflow-x: auto;
}

.dcc-detail-surface :deep(.el-descriptions__cell) {
  padding: 6px 10px;
  overflow-wrap: anywhere;
}

.detail-identity-row {
  flex-wrap: wrap;
}

.detail-file-name {
  font-size: 14px;
  font-weight: 600;
  overflow-wrap: anywhere;
}

.detail-readiness-blockers {
  margin: 8px 0 0;
  padding-left: 20px;
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.detail-viewer-page {
  min-height: 560px;
}

.detail-viewer-page__toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
}

.detail-viewer-page__identity {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.detail-viewer-page__body {
  min-width: 0;
}

.detail-header-shell {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 8px;
}

.detail-header-shell > div {
  min-width: 0;
}

.detail-action-bar {
  display: flex;
  min-width: 320px;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
}

.detail-action-group {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
}

.detail-action-group--primary {
  flex: 1 1 auto;
}

.detail-action-group--more,
.detail-action-group--danger {
  flex: 0 0 auto;
}

.detail-handling-summary {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
  margin-top: 8px;
  padding: 8px;
  border: 1px solid #dbe3ef;
  border-radius: 6px;
  background: #fafcff;
}

.detail-handling-summary__item {
  min-width: 0;
  padding: 2px 0;
}

.detail-handling-summary__label {
  margin-bottom: 4px;
  font-size: 12px;
  line-height: 18px;
  color: #4b5563;
}

.detail-handling-summary__value {
  overflow: hidden;
  color: #172033;
  font-size: 14px;
  font-weight: 600;
  line-height: 20px;
  text-overflow: ellipsis;
  white-space: normal;
  overflow-wrap: anywhere;
}

.detail-handling-summary__value--blocker {
  color: var(--el-color-danger);
}

.controlled-browser-linkage-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
}

.detail-project-code-linkage-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: flex-end;
}

.detail-project-code-linkage-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
}

.detail-project-code-linkage-card {
  min-width: 0;
  padding: 8px;
  border: 1px solid #dbe3ef;
  border-radius: 6px;
  background: #fafcff;
}

.detail-project-code-linkage-card__label {
  margin-bottom: 4px;
  color: #4b5563;
  font-size: 12px;
  line-height: 18px;
}

.detail-project-code-linkage-card__value {
  overflow: hidden;
  color: #172033;
  font-size: 14px;
  font-weight: 600;
  line-height: 20px;
  text-overflow: ellipsis;
  white-space: normal;
  overflow-wrap: anywhere;
}

.controlled-browser-linkage-card {
  min-width: 0;
  padding: 8px;
  border: 1px solid #dbe3ef;
  border-radius: 6px;
  background: #fafcff;
}

.controlled-browser-linkage-card__label {
  margin-bottom: 4px;
  color: #4b5563;
  font-size: 12px;
  line-height: 18px;
}

.controlled-browser-linkage-card__value {
  overflow: hidden;
  color: #172033;
  font-size: 14px;
  font-weight: 600;
  line-height: 20px;
  text-overflow: ellipsis;
  white-space: normal;
  overflow-wrap: anywhere;
}

.controlled-browser-linkage-card__meta {
  overflow: hidden;
  margin-top: 4px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 18px;
  text-overflow: ellipsis;
  white-space: normal;
  overflow-wrap: anywhere;
}

.trace-file-evidence {
  display: flex;
  min-width: 0;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.publish-completion-summary-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
}

.publish-completion-summary-card {
  min-width: 0;
  padding: 8px;
  border: 1px solid #dbe3ef;
  border-radius: 6px;
  background: #fafcff;
}

.publish-completion-summary-card.is-ok {
  border-color: var(--el-color-success-light-5);
  background: var(--el-color-success-light-9);
}

.publish-completion-summary-card.is-warning {
  border-color: var(--el-color-warning-light-5);
  background: var(--el-color-warning-light-9);
}

.publish-completion-summary-card__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  color: #4b5563;
  font-size: 12px;
  line-height: 18px;
}

.publish-completion-summary-card__value {
  overflow: hidden;
  margin-top: 6px;
  color: #172033;
  font-size: 14px;
  font-weight: 600;
  line-height: 20px;
  text-overflow: ellipsis;
  white-space: normal;
  overflow-wrap: anywhere;
}

.publish-completion-summary-card__description {
  margin-top: 6px;
  color: #6b7280;
  font-size: 12px;
  line-height: 18px;
}

.detail-access-explanation {
  display: grid;
  gap: 8px;
  margin-top: 12px;
  padding: 8px;
  border: 1px solid #dbe3ef;
  border-radius: 6px;
  background: #fff;
}

.detail-access-explanation__title {
  color: #172033;
  font-size: 14px;
  font-weight: 600;
}

.detail-access-explanation__grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
}

.detail-access-explanation__item {
  display: grid;
  gap: 4px;
  min-width: 0;
}

.detail-access-explanation__label {
  color: #4b5563;
  font-size: 12px;
  line-height: 18px;
}

.detail-access-explanation__value {
  overflow: hidden;
  color: #172033;
  font-size: 13px;
  font-weight: 600;
  line-height: 20px;
  text-overflow: ellipsis;
  white-space: normal;
  overflow-wrap: anywhere;
}

.detail-table-header {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: space-between;
  gap: 8px;
}

:deep(.controlled-print-record-row--latest) {
  --el-table-tr-bg-color: #fff7db;
  outline: 2px solid var(--el-color-warning);
  outline-offset: -2px;
}

.route-snapshot-summary {
  display: grid;
  gap: 5px;
  min-width: 0;
  font-size: 12px;
  line-height: 18px;
}

.route-snapshot-summary__title {
  overflow: hidden;
  color: #172033;
  font-size: 14px;
  font-weight: 600;
  line-height: 20px;
  text-overflow: ellipsis;
  white-space: normal;
  overflow-wrap: anywhere;
}

.route-snapshot-summary__line {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}

.route-snapshot-summary__meta {
  overflow: hidden;
  color: #4b5563;
  text-overflow: ellipsis;
  white-space: normal;
  overflow-wrap: anywhere;
}

.detail-distribution-summary,
.detail-recovery-summary {
  display: grid;
  gap: 6px;
  min-width: 0;
  font-size: 12px;
  line-height: 18px;
}

.detail-distribution-summary__line {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.detail-distribution-summary__medium {
  min-width: 0;
  overflow: hidden;
  color: #172033;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: normal;
  overflow-wrap: anywhere;
}

.detail-distribution-summary__meta,
.detail-recovery-summary__meta {
  overflow: hidden;
  color: #4b5563;
  text-overflow: ellipsis;
  white-space: normal;
  overflow-wrap: anywhere;
}

.detail-training-summary {
  display: grid;
  gap: 6px;
  min-width: 0;
}

.detail-training-overview {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 8px;
  margin-bottom: 12px;
}

.detail-training-overview__item {
  min-width: 0;
  padding: 8px;
  border: 1px solid #dbe3ef;
  border-radius: 6px;
  background: #f8fbff;
}

.detail-training-overview__item--wide {
  grid-column: span 2;
}

.detail-training-overview__label {
  color: #64748b;
  font-size: 12px;
  line-height: 18px;
}

.detail-training-overview__value {
  margin-top: 4px;
  overflow: hidden;
  color: #172033;
  font-size: 14px;
  font-weight: 600;
  line-height: 20px;
  text-overflow: ellipsis;
  white-space: normal;
  overflow-wrap: anywhere;
}

@media (max-width: 768px) {
  .detail-training-overview__item--wide {
    grid-column: span 1;
  }
}

.detail-training-summary__line {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.detail-training-summary__progress,
.detail-training-summary__time {
  color: #4b5563;
  font-size: 12px;
  line-height: 18px;
}

.detail-lifecycle-timeline {
  padding: 8px;
  border: 1px solid #dbe3ef;
  border-radius: 6px;
  background: #fafcff;
}

.detail-lifecycle-timeline__item {
  position: relative;
  display: grid;
  grid-template-columns: 18px minmax(0, 1fr);
  gap: 8px;
  padding: 8px 0 10px;
}

.detail-lifecycle-timeline__item:not(:last-child)::after {
  position: absolute;
  top: 28px;
  bottom: -2px;
  left: 8px;
  width: 1px;
  background: #dbe3ef;
  content: '';
}

.detail-lifecycle-timeline__marker {
  z-index: 1;
  width: 10px;
  height: 10px;
  margin-top: 7px;
  margin-left: 3px;
  border-radius: 50%;
  background: #1677ff;
  box-shadow: 0 0 0 3px rgb(22 119 255 / 12%);
}

.detail-lifecycle-timeline__content {
  min-width: 0;
}

.detail-lifecycle-timeline__heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.detail-lifecycle-timeline__title {
  overflow: hidden;
  color: #172033;
  font-size: 14px;
  font-weight: 600;
  line-height: 20px;
  text-overflow: ellipsis;
  white-space: normal;
  overflow-wrap: anywhere;
}

.detail-lifecycle-timeline__time {
  margin-top: 3px;
  color: #4b5563;
  font-size: 12px;
  line-height: 18px;
  font-variant-numeric: tabular-nums;
}

.detail-lifecycle-timeline__description,
.detail-lifecycle-timeline__actor {
  margin-top: 4px;
  color: #263247;
  font-size: 13px;
  line-height: 20px;
  word-break: break-word;
}

.detail-lifecycle-timeline__actor {
  color: #4b5563;
}

.detail-viewer-split {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(340px, 400px);
  gap: 16px;
  align-items: start;
}

.detail-viewer-split__file,
.detail-viewer-split__detail {
  min-width: 0;
}

.detail-viewer-split__detail {
  position: sticky;
  top: 12px;
  max-height: calc(100vh - 150px);
  overflow: auto;
  padding: 18px;
  border: 1px solid #dbe3ef;
  border-radius: 6px;
  background: linear-gradient(180deg, #ffffff 0%, #fbfcfe 100%);
  box-shadow: 0 10px 24px rgb(15 23 42 / 6%);
}

.stage-grid {
  display: grid;
  gap: 8px;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
}

.stage-card {
  padding: 8px;
  border: 1px solid var(--el-border-color);
  border-radius: 6px;
  background: var(--el-bg-color);
}

.stage-card.is-current {
  border-color: var(--el-color-primary);
  box-shadow: 0 0 0 1px rgb(64 158 255 / 16%);
}

.stage-card.is-completed {
  background: var(--el-color-success-light-9);
}

.stage-card__meta {
  display: grid;
  gap: 4px;
  margin-top: 10px;
  color: var(--el-text-color-regular);
  font-size: 12px;
  line-height: 1.5;
}

.signature-hash {
  font-family: var(--app-font-family);
  font-size: 12px;
  color: var(--el-text-color-regular);
}

.signature-snapshot-muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 1.5;
}

@media (max-width: 1180px) {
  .detail-header-shell {
    flex-direction: column;
  }

  .detail-action-bar {
    min-width: 0;
    justify-content: flex-start;
  }

  .detail-action-group {
    justify-content: flex-start;
  }

  .detail-handling-summary {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .controlled-browser-linkage-grid,
  .detail-project-code-linkage-grid,
  .detail-access-explanation__grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .detail-viewer-split {
    grid-template-columns: 1fr;
  }

  .detail-viewer-split__detail {
    position: static;
    max-height: none;
  }
}

@media (max-width: 680px) {
  .dcc-detail-surface :deep(.el-card__body) {
    padding: 8px;
  }

  .dcc-detail-surface :deep(.el-pagination) {
    max-width: 100%;
    float: none;
    flex-wrap: wrap;
    height: auto;
    gap: 8px;
  }

  .dcc-detail-surface :deep(.el-pager) {
    flex-wrap: wrap;
  }

  .detail-action-bar,
  .detail-action-group {
    max-width: 100%;
  }

  .detail-action-group :deep(.el-button) {
    max-width: 100%;
    height: auto;
    white-space: normal;
    margin-left: 0;
  }

  .detail-project-code-linkage-grid,
  .controlled-browser-linkage-grid,
  .publish-completion-summary-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .detail-viewer-page__toolbar,
  .detail-lifecycle-timeline__heading,
  .publish-completion-summary-card__header {
    flex-wrap: wrap;
  }

  .detail-handling-summary {
    grid-template-columns: 1fr;
  }

  .detail-access-explanation__grid {
    grid-template-columns: 1fr;
  }

  .detail-handling-summary__value {
    white-space: normal;
  }

  .detail-lifecycle-timeline__heading {
    align-items: flex-start;
  }

  .detail-lifecycle-timeline__title {
    white-space: normal;
  }
}
</style>

<style>
.dcc-signature-dialog .el-dialog__footer {
  display: flex;
  justify-content: space-between;
  gap: 16px;
}
</style>

<style>
.controlled-detail-layout { display: grid; grid-template-columns: minmax(0, 1fr); gap: 16px; color: var(--el-text-color-primary); font-size: 14px; line-height: 22px; }
.controlled-detail-header, .controlled-detail-layout .controlled-detail-card { background: var(--el-bg-color); border: 1px solid var(--el-border-color-light); border-radius: 6px; }
.controlled-detail-header { display: grid; grid-template-columns: minmax(0, 1fr) auto; padding: 20px 20px 0; column-gap: 20px; }
.controlled-detail-header__main { min-width: 0; }
.controlled-detail-header__identity { display: flex; align-items: flex-start; flex-wrap: wrap; gap: 12px; }
.controlled-detail-header h1 { margin: 0; font-size: 24px; line-height: 32px; overflow-wrap: anywhere; }
.controlled-detail-header__facts { display: flex; flex-wrap: wrap; gap: 8px 22px; font-size: 14px; line-height: 22px; margin-top: 8px; }
.controlled-detail-header__facts strong { margin-left: 6px; font-weight: 600; }
.controlled-detail-header__facts em { margin-left: 6px; font-style: normal; color: var(--el-color-primary); }
.controlled-detail-header__actions { display: flex; align-items: flex-start; gap: 8px; }
.controlled-detail-header__actions .el-button + .el-button { margin-left: 0; }
.controlled-detail-tabs { grid-column: 1 / -1; margin-top: 16px; min-width: 0; }
.controlled-detail-tabs .el-tabs__header { margin-bottom: 0; }
.controlled-detail-tabs .el-tabs__nav-wrap::after { height: 1px; }
.controlled-detail-tabs .el-tabs__item { font-size: 14px; line-height: 22px; }
.controlled-detail-tabs .el-tabs__item:not(:focus-visible) { box-shadow: none; outline: none; }
.controlled-detail-tabs .el-tabs__item:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: -3px; border-radius: 2px; }
.controlled-detail-menu .el-dropdown-menu__item { font-size: 14px; line-height: 22px; }
.controlled-detail-menu-reason { display: block; font-size: 13px; line-height: 20px; }
.controlled-detail-layout .controlled-detail-version, .controlled-detail-layout .controlled-detail-distribution, .controlled-detail-layout .controlled-detail-approval { gap: 16px; }
.controlled-detail-layout .controlled-detail-version__top { gap: 16px; align-items: stretch; }
.controlled-detail-layout .controlled-detail-grid { display: grid; grid-template-columns: minmax(0, 7fr) minmax(0, 5fr); gap: 16px; align-items: stretch; }
.controlled-detail-layout .controlled-detail-card { min-width: 0; padding: 20px; }
.controlled-detail-layout h3, .controlled-detail-layout .controlled-detail-section h3 { margin: 0 0 12px; font-size: 18px; line-height: 26px; font-weight: 600; }
.controlled-detail-layout .controlled-detail-section__heading h3 { margin-bottom: 0; }
.controlled-detail-layout .controlled-detail-fields { margin: 0; }
.controlled-detail-layout .controlled-detail-fields > div { display: grid; grid-template-columns: 120px minmax(0, 1fr); gap: 0 12px; padding: 10px 0; border-bottom: 1px solid var(--el-border-color-lighter); }
.controlled-detail-layout .controlled-detail-fields > div:last-child { border-bottom: 0; }
.controlled-detail-layout dt { color: var(--el-text-color-secondary); }
.controlled-detail-layout dd { margin: 0; overflow-wrap: anywhere; color: var(--el-text-color-primary); }
.controlled-detail-layout .controlled-detail-fields--columns { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 0 24px; }
.controlled-detail-layout .el-table { color: var(--el-text-color-primary); font-size: 14px; line-height: 22px; }
.controlled-detail-layout .el-table th, .controlled-detail-layout .el-table td { text-align: left; vertical-align: top; }
.controlled-detail-layout .el-table th { background: var(--el-fill-color-light); color: var(--el-text-color-primary); font-weight: 500; }
.controlled-detail-layout .el-table .cell { white-space: normal; overflow-wrap: anywhere; line-height: 22px; }
.controlled-detail-layout .el-button, .controlled-detail-layout .el-link { font-size: 14px; line-height: 22px; }
.controlled-detail-layout .el-button.is-link { white-space: normal; height: auto; text-align: left; }
.controlled-detail-layout .el-tag, .controlled-detail-layout .controlled-detail-muted, .controlled-detail-layout .controlled-detail-note, .controlled-detail-layout .approval-secondary { font-size: 13px; line-height: 20px; }
.controlled-detail-layout .el-tag { height: auto; min-height: 22px; white-space: normal; }
.controlled-detail-layout .el-descriptions__label { width: 120px; }
.controlled-detail-layout .el-descriptions__content { color: var(--el-text-color-primary); }
.controlled-detail-layout .controlled-detail-facts--labels > div { grid-template-columns: 120px minmax(0, 1fr); gap: 12px; }
.controlled-detail-layout .controlled-detail-header__facts strong, .controlled-detail-layout .el-table .cell, .controlled-detail-layout dd, .controlled-detail-layout .el-descriptions__content { font-variant-numeric: tabular-nums; }
@media (max-width: 1000px) {
  .controlled-detail-header { grid-template-columns: minmax(0, 1fr); }
  .controlled-detail-header__actions { margin-top: 12px; }
  .controlled-detail-layout .controlled-detail-grid, .controlled-detail-layout .controlled-detail-fields--columns { grid-template-columns: minmax(0, 1fr); }
}
</style>

<style scoped src="../shared/approval-signature.css"></style>
