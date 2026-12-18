<template>
  <ContentWrap class="registration-detail-page" data-testid="registration-certificate-detail-page">
    <RequestDetailPanel
      v-if="approvalRequestId && approvalProcessInstanceId"
      :request-id="Number(approvalRequestId)"
      :process-instance-id="approvalProcessInstanceId"
    />
    <el-alert
      v-else-if="invalidRoute"
      type="error"
      show-icon
      :closable="false"
      title="注册证编号无效，无法加载详情"
    />
    <el-alert
      v-else-if="routeIdentityError"
      type="error"
      show-icon
      :closable="false"
      :title="routeIdentityError"
    />
    <el-skeleton v-else-if="loading" :rows="8" animated />
    <el-alert v-else-if="loadError" type="error" show-icon :closable="false" :title="loadError" />
    <el-empty v-else-if="!detail" description="未加载到注册证详情" />
    <div v-else class="registration-certificate-detail">
      <div class="detail-title">
        <div>
          <h2>{{ detail.productName }}</h2>
          <p><el-tag type="info" size="small">{{ certificateTypeLabel }}</el-tag><span class="heading-number">{{ certificateFacts?.certificateType === 'FDA' ? 'K/P号' : '证件编号' }}：{{ displayText(detail.certificateNo) }}</span></p>
        </div>
        <el-tag
          :type="
            getRegistrationCertificateStatusTagType(
              detail.status,
              detail.visualState,
              detail.expiryDate
            )
          "
          effect="dark"
        >
          {{
            formatRegistrationCertificateStatus(
              detail.status,
              detail.visualState,
              detail.expiryDate
            )
          }}
        </el-tag>
        <el-tag
          :type="getRegistrationCertificateReminderTagType(detail.reminderColor, detail.expiryDate)"
        >
          提醒：{{ formatRegistrationCertificateReminder(detail.visualState, detail.expiryDate) }}
        </el-tag>
      </div>

      <el-alert
        v-if="detail.status === 'OLD'"
        title="已被替换的旧版本，已停止使用；原有效期至仅为证载日期，以下证载状态为历史记录"
        type="info"
        :closable="false"
        class="mb-16px"
      />
      <el-alert
        v-if="attachmentActionError"
        type="error"
        show-icon
        :closable="false"
        :title="attachmentActionError"
      />
      <div class="certificate-summary">
        <div><span>注册证类型</span><strong>{{ certificateTypeLabel }}</strong></div>
        <div><span>数据所属公司</span><strong>{{ displayText(detail.ownerCompanyName) }}</strong></div>
        <div><span>{{ certificateFacts?.certificateType === 'FDA' ? '批准日期' : '首次获证日期' }}</span><strong>{{ formatRegistrationCertificateDate(certificateFacts?.certificateType === 'FDA' ? detail.approvalDate : detail.firstObtainedDate) }}</strong></div>
        <div><span>{{ certificateFacts?.certificateType === 'FDA' ? '工厂登记状态' : detail.status === 'OLD' ? '原有效期至' : '有效期至' }}</span><strong>{{ certificateFacts?.certificateType === 'FDA' ? factoryStatusLabel : formatRegistrationCertificateDate(detail.expiryDate) }}</strong></div>
      </div>
      <el-tabs v-model="activeTab" class="detail-navigation" data-testid="registration-certificate-detail-tabs">
        <el-tab-pane label="证件详情" name="basic" />
        <el-tab-pane v-if="visibleMainTabs.includes('files')" :label="`证件与附件（${attachmentCount}）`" name="files" />
        <el-tab-pane v-if="visibleMainTabs.includes('changes')" :label="`变更记录（${changeHistory.length}）`" name="changes" />
        <el-tab-pane v-if="visibleMainTabs.includes('renewals')" :label="`延续记录（${renewalHistory.length}）`" name="renewals" />
        <el-tab-pane v-if="visibleMainTabs.includes('approvals')" label="审批记录" name="approvals" />
      </el-tabs>
      <div class="detail-workspace" :class="{ 'has-aside': activeTab === 'basic' || previewDialogVisible, 'preview-expanded': previewExpanded && previewDialogVisible }">
      <div class="detail-tabs detail-scroll">
        <section v-show="activeTab === 'basic'">
          <DetailFacts :detail="detail" @saved="loadDetail" @preview="openAttachmentPreview" />
        </section>
        <section v-show="activeTab === 'files'">
          <div class="detail-tab-content">
            <el-card v-if="attachmentCount || evidenceError" shadow="never" class="detail-card">
              <template #header>证件与附件</template>
              <p class="material-scope">正式关联材料来自所查证件；历次变更和延续文件按原业务记录保留。</p>
              <div class="file-filters"><el-input v-model="fileQuery" clearable placeholder="搜索文件名称或材料类型" aria-label="搜索证件材料" /><el-select v-model="fileKindFilter" aria-label="筛选材料类型"><el-option label="全部材料类型" value="" /><el-option v-for="kind in materialKinds" :key="kind" :label="kind" :value="kind" /></el-select></div>
              <el-descriptions v-if="detail.registrationFileId && detail.registrationFileName && matchesMaterial(detail.registrationFileName, mainFileLabel)" :column="1" border>
                <el-descriptions-item :label="mainFileLabel">
                  <div
                    v-if="detail.registrationFileId && detail.registrationFileName"
                    class="detail-attachment"
                    data-testid="registration-certificate-detail-attachment"
                  >
                    <span class="detail-attachment__identity">
                      <Icon icon="lucide:paperclip" :size="16" />
                      <span class="detail-attachment__name">{{ detail.registrationFileName }}</span>
                    </span>
                    <span class="detail-attachment__actions">
                      <el-button
                        link
                        type="primary"
                        data-testid="registration-certificate-detail-attachment-preview"
                        @click="
                          openAttachmentPreview(
                            detail.registrationFileId,
                            detail.registrationFileName
                          )
                        "
                      >
                        <Icon icon="lucide:eye" />在线查看
                      </el-button>
                      <el-button
                        v-if="canDirectDownload(detail.registrationFileId)"
                        link
                        type="primary"
                        data-testid="registration-certificate-detail-attachment-download"
                        :disabled="!!downloadingBusinessFileId"
                        :loading="isAttachmentDownloading(detail.registrationFileId)"
                        @click="downloadAttachment(detail.registrationFileId)"
                      >
                        <Icon icon="lucide:download" />下载
                      </el-button>
                    </span>
                  </div>
                  <span v-else>未提供</span>
                </el-descriptions-item>
              </el-descriptions>
              <el-alert
                v-if="evidenceError"
                :title="evidenceError"
                type="error"
                :closable="false"
                class="mt-12px"
              />
              <el-table v-if="otherAttachments.length" :data="filteredOtherAttachments" border class="mt-12px" empty-text="暂无其他附件">
                <el-table-column prop="originalName" label="文件" min-width="220" />
                <el-table-column prop="materialLabel" label="材料类型" min-width="150" />
                <el-table-column label="关联来源" min-width="180"><template #default="{ row }"><el-tag :type="isSelectedVersionFile(row.id) ? 'success' : 'info'">{{ isSelectedVersionFile(row.id) ? detail.status === 'OLD' ? '所查历史证件关联' : '所查证件正式关联' : '历次业务记录材料' }}</el-tag></template></el-table-column>
                <el-table-column label="操作" width="180">
                  <template #default="{ row }">
                    <el-button
                      link
                      type="primary"
                      @click="openAttachmentPreview(row.id, row.originalName)"
                      >在线查看</el-button
                    >
                    <el-button
                      v-if="canDirectDownload(row.id)"
                      link
                      type="primary"
                      :disabled="!!downloadingBusinessFileId"
                      :loading="isAttachmentDownloading(row.id)"
                      @click="downloadAttachment(row.id)"
                      >下载</el-button
                    >
                  </template>
                </el-table-column>
              </el-table>
            </el-card>

            <RegistrationCertificateActionPanel
              v-if="viewMode === 'access-request' || canRequestFileDownload"
              initial-action="access"
              read-only
              :certificate-id="detail.certificateId"
              :version-id="detail.versionId"
              :project-code-id="detail.projectCodeId"
              :business-file-id="detail.registrationFileId"
              :downloadable-files="downloadableFiles"
              :initial-access-request-type="
                routeDownloadFileId || viewMode !== 'access-request' ? 'DOWNLOAD_FILE' : undefined
              "
              :initial-download-business-file-id="routeDownloadFileId"
            />
          </div>
        </section>
        <section v-show="activeTab === 'approvals'">
          <EvidencePanel
            :certificate-id="detail.certificateId"
            :version-id="detail.versionId"
            :authorized-file-ids="downloadAuthorizedFileIds"
            :can-download="canDownloadRegistrationFiles"
            :downloading-file-id="downloadingBusinessFileId"
            @files-loaded="handleEvidenceFilesLoaded"
            @files-changed="evidenceAttachments = $event"
            @load-error="handleEvidenceError"
            @history-loaded="handleEvidenceHistoryLoaded"
            @applications-loaded="approvalCount = $event"
            @preview="openAttachmentPreview"
            @download="downloadAttachment"
          />
        </section>
        <section v-show="activeTab === 'renewals'">
          <el-card
            class="detail-card history-records"
            data-testid="registration-certificate-renewal-history"
            shadow="never"
          >
            <template #header>
              <div class="detail-card__header">
                <span>延续记录</span>
                <el-tag type="info">{{ renewalHistory.length }} 次</el-tag>
              </div>
            </template>

            <el-collapse class="renewal-history">
              <el-collapse-item
                v-for="item in renewalHistory"
                :key="String(item.targetVersionId)"
                :name="String(item.targetVersionId)"
                class="renewal-history__item"
              >
                <template #title
                  ><div class="renewal-history__heading">
                    <div class="renewal-history__version">
                      <strong>延续已建档</strong>
                      <span
                        >记录时间 {{ formatRegistrationCertificateDateTime(item.occurredAt) }}</span
                      >
                    </div>
                    <el-tag :type="getCategoryChangedTagType(item.categoryChanged)">
                      {{ formatCategoryChangedStatus(item.categoryChanged) }}
                    </el-tag>
                  </div></template
                >

                <div class="renewal-history__section-label">操作记录</div>
                <dl class="renewal-history__audit">
                  <div>
                    <dt>延续操作人</dt>
                    <dd>{{ displayOperationName(item.renewalOperatorName) }}</dd>
                  </div>
                  <div>
                    <dt>延续操作时间</dt>
                    <dd>{{
                      formatRegistrationCertificateDateTime(item.renewalOperatedAt, '缺少正式记录')
                    }}</dd>
                  </div>
                  <div>
                    <dt>延续审批人</dt>
                    <dd>{{ displayOperationName(item.renewalApproverName) }}</dd>
                  </div>
                  <div>
                    <dt>延续正式建档时间（北京时间）</dt>
                    <dd>{{
                      formatRegistrationCertificateDateTime(item.renewalApprovedAt, '缺少正式记录')
                    }}</dd>
                  </div>
                </dl>

                <div class="renewal-history__section-label">延续参数</div>
                <dl class="renewal-history__parameters">
                  <div>
                    <dt>批准日期</dt>
                    <dd>{{ formatRegistrationCertificateDate(item.approvalDate) }}</dd>
                  </div>
                  <div>
                    <dt>生效日期</dt>
                    <dd>{{ formatRegistrationCertificateDate(item.effectiveDate) }}</dd>
                  </div>
                  <div>
                    <dt>有效期至</dt>
                    <dd>{{ formatRegistrationCertificateDate(item.expiryDate) }}</dd>
                  </div>
                  <div>
                    <dt>类别是否变更</dt>
                    <dd>{{ formatBooleanChoice(item.categoryChanged) }}</dd>
                  </div>
                  <template v-if="item.categoryChanged">
                    <div>
                      <dt>变更后注册证号</dt>
                      <dd>{{ displayText(item.certificateNo) }}</dd>
                    </div>
                    <div>
                      <dt>变更后类别</dt>
                      <dd>{{ displayText(item.classification) }}</dd>
                    </div>
                  </template>
                </dl>

                <div class="renewal-history__file">
                  <Icon icon="lucide:file-text" />
                  <span class="renewal-history__file-label">延续注册证文件</span>
                  <span v-if="item.originalFileName" class="renewal-history__file-name">
                    {{ item.originalFileName }}
                  </span>
                  <el-tag v-if="item.fileStatus === 'BOUND'" type="success">已归档</el-tag>
                  <el-tag v-else-if="item.fileStatus === 'VOIDED'" type="info">已作废</el-tag>
                  <el-tag v-else type="danger">缺少正式文件</el-tag>
                  <span
                    v-if="
                      item.fileStatus === 'BOUND' && item.businessFileId && item.originalFileName
                    "
                    class="renewal-history__file-actions"
                  >
                    <el-button
                      link
                      type="primary"
                      data-testid="registration-certificate-renewal-attachment-preview"
                      @click="openAttachmentPreview(item.businessFileId, item.originalFileName)"
                    >
                      <Icon icon="lucide:eye" />在线查看
                    </el-button>
                    <el-button
                      v-if="canDirectDownload(item.businessFileId)"
                      link
                      type="primary"
                      data-testid="registration-certificate-renewal-attachment-download"
                      :disabled="!!downloadingBusinessFileId"
                      :loading="isAttachmentDownloading(item.businessFileId)"
                      @click="downloadAttachment(item.businessFileId)"
                    >
                      <Icon icon="lucide:download" />下载
                    </el-button>
                  </span>
                </div>
              </el-collapse-item>
            </el-collapse>
          </el-card>
        </section>
        <section v-show="activeTab === 'changes'">
          <div class="detail-tab-content">
            <el-card
              class="detail-card history-records"
              v-if="changeHistory.length" data-testid="registration-certificate-change-history"
              shadow="never"
            >
              <template #header>
                <div class="detail-card__header">
                  <span>变更履历</span>
                  <el-tag type="info">{{ changeHistory.length }} 条</el-tag>
                </div>
              </template>

              <el-collapse class="change-history">
                <el-collapse-item
                  v-for="item in changeHistory"
                  :key="item.key"
                  :name="item.key"
                  class="change-history__item"
                >
                  <template #title
                    ><div class="change-history__heading">
                      <div>
                        <strong>变更申请</strong>
                        <span class="change-history__muted">
                          提交时间（北京时间）：{{
                            formatRegistrationCertificateDateTime(
                              item.submittedAt || item.occurredAt
                            )
                          }}
                        </span>
                      </div>
                      <el-tag :type="getChangeStatusTagType(item.changeStatus, item.eventType)">
                        {{ formatChangeStatus(item.changeStatus, item.eventType) }}
                      </el-tag>
                    </div></template
                  >
                  <dl class="change-history__facts">
                    <div
                      ><dt>批件批准日期</dt
                      ><dd>{{ formatRegistrationCertificateDate(item.approvalDate) }}</dd></div
                    >
                    <div
                      ><dt>填写人</dt><dd>{{ displayOperationName(item.submittedByName) }}</dd></div
                    >
                    <div
                      ><dt>填写时间（北京时间）</dt
                      ><dd>{{
                        formatRegistrationCertificateDateTime(item.submittedAt || item.occurredAt)
                      }}</dd></div
                    >
                    <div
                      ><dt>审批人</dt><dd>{{ displayOperationName(item.reviewedByName) }}</dd></div
                    >
                    <div
                      ><dt>业务审批处理时间（北京时间）</dt
                      ><dd>{{ formatRegistrationCertificateDateTime(item.reviewedAt) }}</dd></div
                    >
                    <div
                      ><dt>审批结果</dt
                      ><dd>{{ formatChangeStatus(item.changeStatus, item.eventType) }}</dd></div
                    >
                  </dl>
                  <div class="change-history__section-label">变更内容</div>
                  <div class="change-history__items">
                    <table class="change-comparison">
                      <thead><tr><th scope="col">变更项目</th><th scope="col">变更前</th><th scope="col">变更后</th></tr></thead>
                      <tbody>
                        <tr v-for="changeItem in item.items" :key="changeItem.itemType">
                          <th scope="row">{{ formatRegistrationCertificateChangeType(changeItem.itemType) }}</th>
                          <td>{{ formatRegistrationCertificateChangeValue(changeItem.itemType, changeItem.beforeValueJson) }}</td>
                          <td>{{ formatRegistrationCertificateChangeValue(changeItem.itemType, changeItem.afterValueJson) }}</td>
                        </tr>
                      </tbody>
                    </table>
                  </div>
                  <div class="change-history__file">
                    <Icon icon="lucide:file-text" />
                    <span>变更批件文件</span>
                    <span class="change-history__file-name">{{
                      displayText(item.originalFileName)
                    }}</span>
                    <span
                      v-if="
                        item.fileStatus === 'BOUND' &&
                        item.changeStatus === 'APPLIED' &&
                        item.businessFileId &&
                        item.originalFileName
                      "
                      class="change-history__file-actions"
                    >
                      <el-button
                        link
                        type="primary"
                        data-testid="registration-certificate-change-attachment-preview"
                        @click="openAttachmentPreview(item.businessFileId, item.originalFileName)"
                      >
                        <Icon icon="lucide:eye" />在线查看
                      </el-button>
                      <el-button
                        v-if="canDirectDownload(item.businessFileId)"
                        link
                        type="primary"
                        data-testid="registration-certificate-change-attachment-download"
                        :disabled="!!downloadingBusinessFileId"
                        :loading="isAttachmentDownloading(item.businessFileId)"
                        @click="downloadAttachment(item.businessFileId)"
                      >
                        <Icon icon="lucide:download" />下载
                      </el-button>
                    </span>
                  </div>
                </el-collapse-item>
              </el-collapse>
            </el-card>
            <ChangeConfirmationsPanel class="change-confirmations" :certificate-id="detail.certificateId" @state-changed="confirmationState = $event" />
          </div>
        </section>
      </div>
      <aside v-if="activeTab === 'basic' || previewDialogVisible" class="detail-sidebar">
        <section v-if="previewDialogVisible" class="material-preview">
          <div class="sidebar-heading"><strong>材料预览</strong><div><el-button link @click="previewExpanded = !previewExpanded">{{ previewExpanded ? '还原宽度' : '扩大预览' }}</el-button><el-button link aria-label="关闭材料预览" @click="closePreview">关闭</el-button></div></div>
          <div class="preview-filename">{{ selectedPreviewTitle }}</div>
          <el-select :model-value="selectedPreviewFileId" aria-label="切换预览材料" class="preview-selector" @change="selectPreviewFile">
            <el-option v-for="file in previewFiles" :key="String(file.id)" :value="String(file.id)" :label="file.materialLabel + ' · ' + file.originalName" />
          </el-select>
          <ProtectedPdfViewer v-if="selectedPreviewSource" :key="selectedPreviewFileId" :preview-source="selectedPreviewSource" title="附件在线查看" />
          <div class="preview-navigation"><el-button :disabled="previewFileIndex <= 0" @click="stepPreview(-1)">上一份</el-button><el-button v-if="canDirectDownload(selectedPreviewFileId)" :disabled="!!downloadingBusinessFileId" :loading="isAttachmentDownloading(selectedPreviewFileId)" @click="downloadAttachment(selectedPreviewFileId)">下载</el-button><el-button :disabled="previewFileIndex < 0 || previewFileIndex >= previewFiles.length - 1" @click="stepPreview(1)">下一份</el-button></div>
        </section>
        <template v-else>
          <section class="core-materials">
            <div class="sidebar-heading"><strong>{{ detail.status === 'OLD' ? '所查历史证件材料' : '核心证件材料' }}</strong><div><el-tag type="info">{{ coreFiles.length }} 份</el-tag><el-button link type="primary" @click="activeTab = 'files'">全部材料</el-button></div></div>
            <p class="material-scope">按所查证件的正式关联展示，历史记录可在对应页签中核对。</p>
            <el-alert v-if="evidenceError" :title="evidenceError" type="error" :closable="false" />
            <el-skeleton v-else-if="!evidenceLoaded" :rows="3" animated />
            <el-empty v-else-if="!coreFiles.length" description="未提供核心证件材料" :image-size="48" />
            <div v-for="group in coreMaterialGroups" :key="group.label" class="core-material-group">
              <div class="material-group-label"><span>{{ group.label }}</span><span>{{ group.files.length }} 份</span></div>
              <div v-for="file in group.files" :key="String(file.id)" class="core-file">
                <Icon icon="lucide:file-text" :size="24" />
                <div class="core-file-content"><strong>{{ file.originalName }}</strong><div v-if="file.boundAt" class="material-label">归档时间 {{ formatRegistrationCertificateDateTime(file.boundAt) }}</div><div class="core-file-actions"><el-button link type="primary" @click="openAttachmentPreview(file.id, file.originalName)">在线查看</el-button><el-button v-if="canDirectDownload(file.id)" link type="primary" :disabled="!!downloadingBusinessFileId" :loading="isAttachmentDownloading(file.id)" @click="downloadAttachment(file.id)">下载</el-button></div></div>
              </div>
            </div>
            <el-button class="all-materials" link type="primary" @click="activeTab = 'files'">查看全部证件与附件（{{ attachmentCount }}）</el-button>
          </section>
          <section class="core-materials records-shortcuts"><div class="sidebar-heading"><strong>业务记录</strong></div><el-button v-if="visibleMainTabs.includes('changes')" text @click="activeTab = 'changes'">变更记录 · {{ changeHistory.length }}</el-button><el-button v-if="visibleMainTabs.includes('renewals')" text @click="activeTab = 'renewals'">延续记录 · {{ renewalHistory.length }}</el-button><el-button text @click="activeTab = 'approvals'">审批申请 · {{ approvalCount }} / 字段快照 · {{ snapshotCount }}</el-button></section>
        </template>
      </aside>
      </div>
    </div>


  </ContentWrap>
</template>

<script setup lang="ts">
import DetailFacts from './DetailFacts.vue'
import EvidencePanel from '../history/EvidencePanel.vue'
import { parseFacts } from '../shared/facts'
import { formatRegistrationCertificateChangeType, formatRegistrationCertificateChangeValue } from '../shared/changeDisplay'
import ChangeConfirmationsPanel from '../components/ChangeConfirmationsPanel.vue'
import RequestDetailPanel from '../approval/RequestDetailPanel.vue'
import { computed, onActivated, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { formatRegistrationCertificateDateTime } from '../shared/dateTimeDisplay'
import {
  downloadRegistrationCertificateFile,
  getRegistrationCertificateFileDownloadGrantStatuses,
  getRegistrationCertificateAccessRequestStatus,
  getRegistrationCertificateDetail,
  getRegistrationCertificateHistory,
  type DccRegistrationCertificateDetailVO,
  type DccRegistrationCertificateHistoryItemVO
} from '@/api/dcc/registrationCertificate'
import {
  buildDccRegistrationCertificatePreviewSource,
  type OnlineFilePreviewSource
} from '@/api/common/filePreview'
import { downloadByData } from '@/utils/filt'
import { generateUUID } from '@/utils'
import { checkPermi } from '@/utils/permission'
import { useUserStore } from '@/store/modules/user'
import { normalizeRouteQueryValue, parsePositiveRouteQueryId } from '@/utils/routeQueryId'
import ProtectedPdfViewer from '@/views/dcc/controlled-file/view/index.vue'
import RegistrationCertificateActionPanel from '../workflow/ActionPanel.vue'
import {
  displayText,
  formatRegistrationCertificateDate,
  formatRegistrationCertificateReminder,
  formatRegistrationCertificateStatus,
  getRegistrationCertificateReminderTagType,
  getRegistrationCertificateStatusTagType,
  resolveRegistrationCertificateUserMessage
} from '../shared/state'

defineOptions({ name: 'DccRegistrationCertificateDetail' })

const props = defineProps<{
  id?: string | number
}>()

const route = useRoute()
// Keep-alive instances must only load for the route that owns this instance.
const detailPagePath = route.path
const userStore = useUserStore()
const canDownloadRegistrationFiles = computed(() =>
  checkPermi(['dcc:registration-certificate:access-request:create', 'dcc:registration-certificate:access-request:approve'])
)
const canRequestFileDownload = computed(() =>
  checkPermi(['dcc:registration-certificate:access-request:create']) &&
  !userStore.getRoles.includes('dcc_registration_certificate_approver')
)
const REGISTRATION_CERTIFICATE_ACCESS_BUSINESS_KEY_PREFIX = 'DCC_REG_CERT_ACCESS:'
const approvalRequestId=computed(()=>parsePositiveRouteQueryId(route.query.requestId))
const approvalProcessInstanceId=computed(()=>normalizeRouteQueryValue(route.query.processInstanceId))
const routeCertificateId = computed(() => parsePositiveRouteQueryId(route.params.id))
const accessRequestId = computed(() => {
  const businessKey = normalizeRouteQueryValue(props.id)
  if (!businessKey.startsWith(REGISTRATION_CERTIFICATE_ACCESS_BUSINESS_KEY_PREFIX)) {
    return ''
  }
  return parsePositiveRouteQueryId(
    businessKey.slice(REGISTRATION_CERTIFICATE_ACCESS_BUSINESS_KEY_PREFIX.length)
  )
})
const accessRequestCertificateId = ref('')
const detailVersionId = computed(() => parsePositiveRouteQueryId(route.query.versionId))
const routeDownloadFileId = computed(() => parsePositiveRouteQueryId(route.query.downloadFileId))
const viewMode = computed(() => {
  if (route.query.mode === 'access-request') return 'access-request'
  if (route.query.mode === 'old-detail') return 'old-detail'
  return 'current'
})
const invalidRoute = computed(() => !routeCertificateId.value && !accessRequestId.value)
const loading = ref(false)
const loadError = ref('')
let detailLoadVersion = 0
const detail = ref<DccRegistrationCertificateDetailVO>()
const history = ref<DccRegistrationCertificateHistoryItemVO[]>([])
const routeIdentityError = ref('')
const previewDialogVisible = ref(false)
const selectedPreviewSource = ref<OnlineFilePreviewSource | null>(null)
const selectedPreviewTitle = ref('')
const downloadingBusinessFileId = ref('')
const downloadAuthorizedFileIds = ref<Set<string>>(new Set())
const evidenceFileIds = ref<Array<number | string>>([])
type EvidenceAttachment = {
  id: number | string
  originalName: string
  fileKind: string
  materialLabel: string
  boundAt?: string | number
}
const activeTab = ref('basic')
const fileQuery = ref('')
const fileKindFilter = ref('')
const previewExpanded = ref(false)
const selectedPreviewFileId = ref('')
const approvalCount = ref(0)
const evidenceAttachments = ref<EvidenceAttachment[]>([])
const evidenceError = ref('')
const evidenceLoaded = ref(false)
const snapshotCount = ref(0)
const confirmationState = ref({ loading: true, count: 0, error: '' })
const certificateFacts = computed(() => detail.value ? parseFacts(detail.value.factsJson) : undefined)
const handleEvidenceError = (error: string) => {
  evidenceError.value = error
  if (error) evidenceLoaded.value = true
}
const handleEvidenceHistoryLoaded = (count: number) => {
  snapshotCount.value = count
  evidenceLoaded.value = true
}

const otherAttachments = computed(() => {
  const files = [...evidenceAttachments.value]
  history.value.forEach((item) => {
    if (!item.businessFileId || !item.originalFileName || item.fileStatus !== 'BOUND') return
    if (
      item.fileKind !== 'REGISTRATION_CERTIFICATE' &&
      !(item.fileKind === 'CHANGE_APPROVAL' && item.changeStatus === 'APPLIED')
    )
      return
    files.push({
      id: item.businessFileId,
      originalName: item.originalFileName,
      fileKind: item.fileKind,
      materialLabel:
        item.fileKind === 'CHANGE_APPROVAL'
          ? '变更批件'
          : '延续注册证文件'
    })
  })
  const seen = new Set<string>(
    detail.value?.registrationFileId ? [String(detail.value.registrationFileId)] : []
  )
  return files.filter((file) => {
    if (seen.has(String(file.id))) return false
    seen.add(String(file.id))
    return true
  })
})
const materialKinds = computed(() => [...new Set([mainFileLabel.value, ...otherAttachments.value.map(file => file.materialLabel)])])
const matchesMaterial = (name: string, label: string) => (!fileKindFilter.value || fileKindFilter.value === label) && (name + ' ' + label).toLowerCase().includes(fileQuery.value.trim().toLowerCase())
const filteredOtherAttachments = computed(() => otherAttachments.value.filter(file => matchesMaterial(file.originalName, file.materialLabel)))
const isSelectedVersionFile = (id: number | string) => String(id) === String(detail.value?.registrationFileId) || evidenceAttachments.value.some(file => String(file.id) === String(id))
const attachmentCount = computed(
  () => otherAttachments.value.length + (detail.value?.registrationFileId ? 1 : 0)
)
watch(
  [routeCertificateId, accessRequestId, detailVersionId, viewMode, routeDownloadFileId],
  () => {
    activeTab.value =
      viewMode.value === 'access-request' || routeDownloadFileId.value ? 'files' : 'basic'
  },
  { immediate: true }
)
const handleEvidenceFilesLoaded = async (ids: Array<number | string>) => {
  evidenceFileIds.value = ids
  try {
    await loadDownloadGrantStatuses(detailLoadVersion)
  } catch (error) {
    attachmentActionError.value = resolveRegistrationCertificateUserMessage(error, '下载申请状态读取失败')
  }
}
const canDirectDownload = (businessFileId: number | string) =>
  canDownloadRegistrationFiles.value && downloadAuthorizedFileIds.value.has(String(businessFileId))
const attachmentActionError = ref('')
const isHistoryItemForCurrentDetailVersion = (item: DccRegistrationCertificateHistoryItemVO) =>
  !isOldRegistrationCertificateDetail.value
  || !detail.value?.versionId
  || !item.targetVersionId
  || String(item.targetVersionId) === String(detail.value.versionId)
const renewalHistory = computed(() => history.value
  .filter((item) => item.eventType === 'RENEWAL_UPLOADED')
  .slice()
  .reverse())
const changeHistory = computed(() => {
  const grouped = new Map<string, DccRegistrationCertificateHistoryItemVO & {
    key: string
    items: DccRegistrationCertificateHistoryItemVO[]
  }>()
  history.value
    .filter((item) => item.eventType === 'CHANGE_SUBMITTED' || item.eventType === 'CHANGE_APPLIED')
    .filter(isHistoryItemForCurrentDetailVersion)
    .forEach((item) => {
      const key = String(item.changeId)
      const existing = grouped.get(key)
      if (existing) {
        existing.items.push(item)
        return
      }
      grouped.set(key, { ...item, key, items: [item] })
    })
  return Array.from(grouped.values()).reverse()
})

const visibleMainTabs = computed(() => {
  const tabs = ['basic']
  const canUpload = detail.value?.status === 'CURRENT' && certificateFacts.value && ['DOMESTIC', 'CE'].includes(certificateFacts.value.certificateType) && checkPermi(['dcc:registration-certificate:renewal:upload'])
  if (attachmentCount.value || !evidenceLoaded.value || evidenceError.value || canUpload || viewMode.value === 'access-request') tabs.push('files')
  if (!evidenceLoaded.value || evidenceError.value || approvalCount.value || snapshotCount.value) tabs.push('approvals')
  if (renewalHistory.value.length) tabs.push('renewals')
  if (changeHistory.value.length || confirmationState.value.loading || confirmationState.value.error || confirmationState.value.count) tabs.push('changes')
  return tabs
})
watch([visibleMainTabs, loading], ([mainTabs]) => {
  if (detail.value && !loading.value && !mainTabs.includes(activeTab.value)) activeTab.value = 'basic'
}, { flush: 'post' })

const formatBooleanChoice = (value?: boolean) => {
  if (value === true) return '是'
  if (value === false) return '否'
  return '缺少正式记录'
}

const displayOperationName = (value?: string) => {
  if (typeof value !== 'string' || !value.trim()) return '缺少正式记录'
  return value.trim()
}

const formatCategoryChangedStatus = (value?: boolean) => {
  if (value === true) return '类别已变更'
  if (value === false) return '类别未变更'
  return '类别变更记录缺失'
}

const getCategoryChangedTagType = (value?: boolean) => {
  if (value === true) return 'warning'
  if (value === false) return 'info'
  return 'danger'
}

const formatChangeStatus = (status?: string, eventType?: string) => {
  if (status === 'APPLIED') return '已变更'
  if (status === 'PENDING_APPROVAL') return '待审批'
  if (status === 'REJECTED') return '已驳回'
  if (eventType === 'CHANGE_APPLIED') return '已变更'
  if (eventType === 'CHANGE_SUBMITTED') return '待审批'
  return '记录缺失'
}

const getChangeStatusTagType = (status?: string, eventType?: string) => {
  const normalized = formatChangeStatus(status, eventType)
  if (normalized === '已变更') return 'success'
  if (normalized === '已驳回') return 'danger'
  if (normalized === '待审批') return 'warning'
  return 'info'
}

const certificateTypeLabel = computed(() => certificateFacts.value?.certificateType === 'DOMESTIC' ? '国内（NMPA）' : certificateFacts.value?.certificateType ?? '')
const mainFileLabel = computed(() => certificateFacts.value?.certificateType === 'FDA' ? '批准信函' : certificateFacts.value?.certificateType === 'CE' ? 'CE证书' : '注册证文件')
const factoryStatusLabel = computed(() => ({ ACTIVE: 'Active 激活', INACTIVE: 'Inactive 非激活' }[certificateFacts.value?.factoryRegistrationStatus] ?? '未记录'))
const coreFiles = computed<EvidenceAttachment[]>(() => {
  const files = evidenceAttachments.value.filter(file => !['CHANGE_APPROVAL', 'REGISTRATION_CERTIFICATE', 'RENEWAL_ACCEPTANCE_RECEIPT', 'RENEWAL_SUPPLEMENT_NOTICE'].includes(file.fileKind))
  if (detail.value?.registrationFileId && detail.value.registrationFileName) files.unshift({ id: detail.value.registrationFileId, originalName: detail.value.registrationFileName, fileKind: 'REGISTRATION_CERTIFICATE', materialLabel: mainFileLabel.value })
  const seen = new Set<string>()
  return files.filter(file => { const key = String(file.id); if (seen.has(key)) return false; seen.add(key); return true })
})
const coreMaterialGroups = computed(() => {
  const groups = new Map<string, EvidenceAttachment[]>()
  coreFiles.value.forEach(file => { const files = groups.get(file.materialLabel) ?? []; files.push(file); groups.set(file.materialLabel, files) })
  return [...groups.entries()].map(([label, files]) => ({ label, files }))
})
const previewFiles = computed(() => {
  const files = [...coreFiles.value, ...otherAttachments.value]
  if (selectedPreviewFileId.value && !files.some(file => String(file.id) === selectedPreviewFileId.value)) files.unshift({ id: selectedPreviewFileId.value, originalName: selectedPreviewTitle.value, fileKind: '', materialLabel: '所选历史材料' })
  const seen = new Set<string>()
  return files.filter(file => { const key = String(file.id); if (seen.has(key)) return false; seen.add(key); return true })
})
const previewFileIndex = computed(() => previewFiles.value.findIndex(file => String(file.id) === selectedPreviewFileId.value))
const closePreview = () => { previewDialogVisible.value = false; selectedPreviewSource.value = null; selectedPreviewFileId.value = ''; previewExpanded.value = false }
const selectPreviewFile = (id: string) => { const file = previewFiles.value.find(file => String(file.id) === id); if (file) openAttachmentPreview(file.id, file.originalName) }
const stepPreview = (offset: number) => { const file = previewFiles.value[previewFileIndex.value + offset]; if (file) openAttachmentPreview(file.id, file.originalName) }

const openAttachmentPreview = (businessFileId: number | string, fileName: string) => {
  attachmentActionError.value = ''
  selectedPreviewSource.value = buildDccRegistrationCertificatePreviewSource(businessFileId)
  selectedPreviewFileId.value = String(businessFileId)
  selectedPreviewTitle.value = fileName
  previewDialogVisible.value = true
}

const isAttachmentDownloading = (businessFileId: number | string) =>
  downloadingBusinessFileId.value === String(businessFileId)



const isOldRegistrationCertificateDetail = computed(() =>
  viewMode.value === 'old-detail' || detail.value?.status === 'OLD'
)

const expiredRegistrationCertificateFileIds = computed(() => {
  const ids = new Set<string>()
  if (!isOldRegistrationCertificateDetail.value) {
    return ids
  }
  if (detail.value?.registrationFileId) {
    ids.add(String(detail.value.registrationFileId))
  }
  history.value.forEach((item) => {
    if (!item.businessFileId || (item.fileKind !== 'REGISTRATION_CERTIFICATE' && item.fileKind !== 'CHANGE_APPROVAL')) {
      return
    }
    if (String(item.targetVersionId) !== String(detail.value?.versionId)) {
      return
    }
    ids.add(String(item.businessFileId))
  })
  return ids
})

const isExpiredRegistrationCertificateDownload = (businessFileId: number | string) =>
  isOldRegistrationCertificateDetail.value
  && expiredRegistrationCertificateFileIds.value.has(String(businessFileId))

const resolveAttachmentDownloadError = (error: unknown) => resolveRegistrationCertificateUserMessage(
  error,
  '注册证附件下载失败，请检查文件授权和文件状态后重试。'
)

const downloadAttachment = async (businessFileId: number | string) => {
  if (!canDownloadRegistrationFiles.value) {
    attachmentActionError.value = '当前账号没有注册证文件下载权限。'
    return
  }
  if (downloadingBusinessFileId.value) return
  attachmentActionError.value = ''
  downloadingBusinessFileId.value = String(businessFileId)
  try {
    const result = await downloadRegistrationCertificateFile(businessFileId)
    const expired = isExpiredRegistrationCertificateDownload(businessFileId)
    const savedFileName = result.fileName
    console.info('[registration-certificate-download]', {
      businessFileId: String(businessFileId),
      viewMode: viewMode.value,
      detailStatus: detail.value?.status,
      routeVersionId: detailVersionId.value,
      registrationFileId: detail.value?.registrationFileId ? String(detail.value.registrationFileId) : '',
      sourceFileName: result.fileName,
      savedFileName,
      expired
    })
    downloadByData(result.blob, savedFileName, result.blob.type || 'application/octet-stream')
    try {
      await loadDownloadGrantStatuses(detailLoadVersion)
    } catch (error) {
      attachmentActionError.value = '已向浏览器发起文件保存，但下载授权状态刷新失败。请检查浏览器下载记录并刷新页面：' + resolveRegistrationCertificateUserMessage(error, '无法刷新下载授权状态')
    }
  } catch (error) {
    attachmentActionError.value = resolveAttachmentDownloadError(error)
  } finally {
    downloadingBusinessFileId.value = ''
  }
}

type DownloadableFileOption = {
  businessFileId: number | string
  fileKind: string
  label: string
}

const downloadableFiles = computed<DownloadableFileOption[]>(() => {
  if (!detail.value) {
    return []
  }
  const files: DownloadableFileOption[] = []
  if (detail.value.registrationFileId) {
    files.push({
      businessFileId: detail.value.registrationFileId,
      fileKind: 'REGISTRATION_CERTIFICATE',
      label: (detail.value.status === 'OLD' ? '历史' : '') + mainFileLabel.value
    })
  }
  let changeApprovalFileIndex = 0
  history.value.forEach((item) => {
    if (!item.businessFileId) {
      return
    }
    if (item.fileKind === 'CHANGE_APPROVAL' && item.fileStatus === 'BOUND' && item.changeStatus === 'APPLIED') {
      changeApprovalFileIndex += 1
      files.push({
        businessFileId: item.businessFileId,
        fileKind: item.fileKind,
        label: `变更批件文件 ${changeApprovalFileIndex}`
      })
      return
    }
    if (item.fileKind === 'REGISTRATION_CERTIFICATE' && item.fileStatus === 'BOUND') {
      files.push({
        businessFileId: item.businessFileId,
        fileKind: item.fileKind,
        label: '延续注册证文件'
      })
    }
  })
  evidenceAttachments.value.forEach(file => {
    files.push({ businessFileId: file.id, fileKind: file.fileKind, label: file.materialLabel + '：' + file.originalName })
  })
  const seen = new Set<string>()
  return files.filter((file) => {
    const key = String(file.businessFileId)
    if (seen.has(key)) {
      return false
    }
    seen.add(key)
    return true
  })
})

const loadDownloadGrantStatuses = async (version: number) => {
  downloadAuthorizedFileIds.value = new Set()
  const businessFileIds = [...new Set([...downloadableFiles.value.map((file) => file.businessFileId), ...evidenceFileIds.value])]
  if (!canDownloadRegistrationFiles.value || businessFileIds.length === 0) {
    return
  }
  const statuses = await getRegistrationCertificateFileDownloadGrantStatuses(businessFileIds)
  if (version !== detailLoadVersion) return
  downloadAuthorizedFileIds.value = new Set(
    statuses
      .filter((status) => status.canDownload)
      .map((status) => String(status.businessFileId))
  )
}

const resolveCertificateIdForDetail = async () => {
  const version = detailLoadVersion
  if (routeCertificateId.value) {
    return routeCertificateId.value
  }
  if (!accessRequestId.value) {
    return ''
  }
  const status = await getRegistrationCertificateAccessRequestStatus(accessRequestId.value)
  if (version !== detailLoadVersion) return ''
  const resolvedCertificateId = parsePositiveRouteQueryId(status.certificateId)
  if (!resolvedCertificateId) {
    routeIdentityError.value = '该访问申请未关联有效注册证，无法加载详情，请重新打开申请；仍有问题时请联系管理员。'
    return ''
  }
  accessRequestCertificateId.value = resolvedCertificateId
  return resolvedCertificateId
}

const loadDetail = async () => {
  const version = ++detailLoadVersion
  detail.value = undefined
  history.value = []
  evidenceFileIds.value = []
  evidenceAttachments.value = []
  evidenceError.value = ''
  approvalCount.value = 0
  snapshotCount.value = 0
  evidenceLoaded.value = false
  confirmationState.value = { loading: true, count: 0, error: '' }
  loadError.value = ''
  loading.value = false
  closePreview()
  downloadAuthorizedFileIds.value = new Set()
  routeIdentityError.value = ''
  accessRequestCertificateId.value = ''
  if (route.path !== detailPagePath) return
  if (approvalRequestId.value && approvalProcessInstanceId.value) return
  if (invalidRoute.value) return
  const versionId = detailVersionId.value
  loading.value = true
  try {
    const resolvedCertificateId = await resolveCertificateIdForDetail()
    if (!resolvedCertificateId || version !== detailLoadVersion) return
    const loadedDetail = await getRegistrationCertificateDetail(resolvedCertificateId, versionId)
    if (version !== detailLoadVersion) return
    if (!loadedDetail) throw new Error('注册证详情查询未返回数据，请重新打开详情')
    detail.value = loadedDetail
    const loadedHistory = await getRegistrationCertificateHistory(resolvedCertificateId, loadedDetail.versionId)
    if (version !== detailLoadVersion) return
    history.value = loadedHistory
    await loadDownloadGrantStatuses(version)
  } catch (error) {
    if (version !== detailLoadVersion) return
    detail.value = undefined
    history.value = []
    loadError.value = error instanceof Error ? error.message : String(error)
  } finally {
    if (version === detailLoadVersion) loading.value = false
  }
}

watch([() => route.path, routeCertificateId, accessRequestId, detailVersionId, approvalRequestId, approvalProcessInstanceId], loadDetail, { immediate: true })
onActivated(() => {
  if (!loading.value) void loadDetail()
})

onBeforeUnmount(() => {
  ++detailLoadVersion
})
</script>

<style scoped>
.detail-tabs {
  min-width: 0;
}
.detail-tab-content {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.detail-tabs :deep(.el-tabs__item) {
  min-height: 44px;
  padding: 0 16px;
}
.basic-detail-tabs :deep(.el-tabs__item) {
  height: 38px;
  min-height: 38px;
  font-size: 13px;
}
.detail-tabs :deep(.el-collapse-item__title) {
  height: auto;
  min-height: 52px;
  padding: 10px 0;
  line-height: 22px;
}
.detail-tabs :deep(.el-collapse-item__header) {
  height: auto;
  min-height: 52px;
}
.detail-tabs :deep(.el-collapse-item__content) {
  padding-bottom: 12px;
}
.renewal-history__heading,
.change-history__heading {
  width: 100%;
  padding-right: 12px;
  text-align: left;
}


.registration-detail-page {
  --el-color-primary: #008f86;
  --el-color-primary-light-3: #4db1aa;
  --el-color-primary-light-5: #80c7c2;
  --el-color-primary-light-7: #b3ddd9;
  --el-color-primary-light-8: #cce9e7;
  --el-color-primary-light-9: #e6f5f2;
  --el-color-primary-dark-2: #00726b;
  min-width: 0;
}

.registration-detail-page :deep(.el-card__body) {
  padding: 12px;
}

.registration-certificate-detail {
  min-width: 0;
  font-size: 13px;
}

.detail-card :deep(.el-card__header) {
  padding: 8px 12px;
  background: var(--el-fill-color-light);
  font-size: 14px;
  font-weight: 600;
}

.detail-title {
  flex-wrap: wrap;
}

.detail-title > div {
  flex: 1 1 260px;
  min-width: 0;
}

.detail-title h2 {
  font-size: 16px;
}

.detail-title h2,
.detail-title p {
  overflow-wrap: anywhere;
}

.detail-title :deep(.el-tag) {
  max-width: 100%;
  height: auto;
  min-height: 24px;
  white-space: normal;
  overflow-wrap: anywhere;
}

.registration-certificate-detail :deep(.el-descriptions__table) {
  table-layout: fixed;
}

.registration-certificate-detail :deep(.el-descriptions__cell) {
  padding: 6px 10px;
  font-size: 13px;
  overflow-wrap: anywhere;
}

.registration-certificate-detail :deep(.el-descriptions__label) {
  width: 112px;
}

.registration-certificate-detail :deep(.el-descriptions) {
  --el-descriptions-table-border: var(--el-border-color-lighter);
}

.detail-facts-form :deep(.el-col-12),
.detail-facts-form :deep(.el-col-md-12) {
  flex: 0 0 33.3333%;
  max-width: 33.3333%;
  width: 33.3333%;
}

.basic-detail-tabs :deep(.el-tabs__content),
.detail-tabs :deep(.el-tabs__content) {
  min-width: 0;
}

.basic-detail-tabs :deep(.el-tab-pane) {
  min-width: 0;
}

.detail-card :deep(.el-table) {
  width: 100%;
  --el-table-header-bg-color: var(--el-fill-color-light);
}

.detail-card :deep(.el-table__cell) {
  padding: 6px 0;
}

.detail-card :deep(.el-empty) {
  padding: 16px 0;
}

.detail-attachment,
.renewal-history__file,
.renewal-history__version,
.change-history__heading > div,
.change-history__file-actions,
.renewal-history__file-actions,
.detail-attachment__actions {
  flex-wrap: wrap;
  min-width: 0;
}

.registration-certificate-detail :deep(.el-button) {
  min-height: 32px;
}

.registration-certificate-detail {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.detail-title {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 8px;
}

.detail-title h2 {
  margin: 0 0 6px;
}

.detail-title p {
  margin: 0;
  color: var(--el-text-color-secondary);
}

.detail-card {
  margin-top: 0;
  min-width: 0;
}

.detail-card__header,
.renewal-history__heading,
.renewal-history__file {
  display: flex;
  align-items: center;
}

.detail-card__header,
.renewal-history__heading {
  justify-content: space-between;
  gap: 8px;
}

.detail-card__header {
  font-weight: 600;
}

.history-records :deep(.el-card__header),
.change-confirmations :deep(.el-card__header) { padding: 9px 12px; background: var(--el-fill-color-light); }
.history-records .detail-card__header > span:first-child,
.change-confirmations :deep(.el-card__header) { border-left: 3px solid var(--el-color-primary); padding-left: 8px; }
.history-records :deep(.el-card__body) { padding: 0 12px; }
.history-records :deep(.el-collapse) { border-top: 0; }
.history-records :deep(.el-collapse-item__header) { min-height: 52px; height: auto; line-height: 1.6; padding: 10px 0; }
.history-records :deep(.el-collapse-item__content) { padding: 0 0 14px; }
.renewal-history__heading,.change-history__heading { width: 100%; justify-content: space-between; gap: 12px; }
.renewal-history__version,.change-history__heading,.change-history__heading > div { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.renewal-history__version strong,.change-history__heading strong { font-size: 13px; color: var(--el-text-color-primary); }
.renewal-history__version span,.change-history__muted { color: var(--el-text-color-secondary); font-size: 12px; font-weight: normal; }
.renewal-history__section-label,.change-history__section-label { margin: 12px 0 8px; color: var(--el-text-color-primary); font-weight: 600; font-size: 13px; }
.renewal-history__parameters,.renewal-history__audit,.change-history__facts { display: grid; grid-template-columns: repeat(2,minmax(0,1fr)); margin: 0; border-top: 1px solid var(--el-border-color-lighter); }
.renewal-history__parameters > div,.renewal-history__audit > div,.change-history__facts > div { display: grid; grid-template-columns: minmax(120px,32%) minmax(0,1fr); gap: 10px; min-width: 0; padding: 9px 12px; border-bottom: 1px solid var(--el-border-color-lighter); }
.renewal-history__parameters dt,.renewal-history__audit dt,.change-history__facts dt { color: var(--el-text-color-secondary); font-size: 12px; line-height: 1.6; }
.renewal-history__parameters dd,.renewal-history__audit dd,.change-history__facts dd { margin: 0; min-width: 0; line-height: 1.6; overflow-wrap: anywhere; }
.change-history__items { overflow-x: auto; }
.change-comparison { width: 100%; table-layout: fixed; border-collapse: collapse; font-size: 13px; }
.change-comparison th,.change-comparison td { border: 1px solid var(--el-border-color-lighter); padding: 9px 12px; text-align: left; vertical-align: top; overflow-wrap: anywhere; white-space: pre-wrap; line-height: 1.6; }
.change-comparison th { background: var(--el-fill-color-light); font-weight: 500; }
.change-comparison th:first-child { width: 18%; }
.renewal-history__file,.change-history__file { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; padding: 10px 12px; margin-top: 12px; background: var(--el-fill-color-lighter); border: 1px solid var(--el-border-color-lighter); border-radius: 3px; }
.renewal-history__file-label,.change-history__file > span:first-of-type { color: var(--el-text-color-secondary); }
.renewal-history__file-name,.change-history__file-name { flex: 1; min-width: 120px; overflow-wrap: anywhere; }
.change-confirmations { margin-top: 0; }
@media(max-width:900px) { .renewal-history__parameters,.renewal-history__audit,.change-history__facts { grid-template-columns: 1fr; } .change-comparison { min-width: 560px; } }

.change-history__file-actions,
.renewal-history__file-actions,
.detail-attachment__actions {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  margin-left: auto;
}

.change-history__file-actions :deep(.el-button),
.renewal-history__file-actions :deep(.el-button),
.detail-attachment__actions :deep(.el-button) {
  gap: 4px;
  margin-left: 0;
}

.detail-enterprise-names {
  margin: 0;
  white-space: pre-wrap;
  word-break: break-word;
}

.detail-attachment {
  display: inline-flex;
  max-width: 100%;
  align-items: center;
  gap: 8px;
  color: var(--el-text-color-primary);
}

.detail-attachment__name {
  min-width: 0;
  overflow-wrap: anywhere;
}

.detail-attachment__identity {
  display: inline-flex;
  min-width: 0;
  align-items: center;
  gap: 8px;
}

.detail-remark {
  margin: 0;
  white-space: pre-wrap;
  word-break: break-word;
}

@media (min-width: 721px) and (max-width: 1000px) {
  .renewal-history__parameters,
  .renewal-history__audit,
  .change-history__facts {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 720px) {
  .detail-facts-form :deep(.el-col-12) {
    flex: 0 0 100%;
    max-width: 100%;
    width: 100%;
  }

  .renewal-history__heading,
  .renewal-history__version,
  .renewal-history__file {
    align-items: flex-start;
    flex-direction: column;
  }

  .renewal-history__parameters,
  .renewal-history__audit {
    grid-template-columns: 1fr;
  }

  .change-history__heading,
  .change-history__heading > div {
    align-items: flex-start;
    flex-direction: column;
  }

  .change-history__facts,
  .change-history__value {
    grid-template-columns: 1fr;
  }

  .renewal-history__file-actions,
  .detail-attachment__actions {
    width: 100%;
    flex-wrap: wrap;
    margin-left: 0;
  }

  .detail-attachment {
    display: flex;
    width: 100%;
    align-items: flex-start;
    flex-direction: column;
  }
}

.certificate-summary { display: grid; grid-template-columns: repeat(4,minmax(0,1fr)); padding: 14px 0; border-top: 1px solid var(--el-border-color-lighter); gap: 16px; }
.certificate-summary > div { border-left: 1px solid var(--el-border-color-lighter); padding-left: 16px; min-width: 0; }
.certificate-summary > div:first-child { border: 0; padding-left: 0; }
.certificate-summary span,.material-label,.material-scope { color: var(--el-text-color-secondary); font-size: 12px; }
.certificate-summary strong { display: block; margin-top: 5px; font-size: 15px; overflow-wrap: anywhere; }
.detail-title h2 { font-size: 22px; }
.detail-workspace { display: grid; grid-template-columns: minmax(0,1fr); gap: 14px; align-items: start; }
.detail-workspace.has-aside { grid-template-columns: minmax(0,1.7fr) minmax(300px,1fr); }
.detail-workspace.preview-expanded { grid-template-columns: minmax(0,.8fr) minmax(0,1.2fr); }
.detail-sidebar { min-width: 0; min-height: 0; overflow: auto; }
.core-materials,.material-preview { border: 1px solid var(--el-border-color-lighter); border-radius: 4px; background: var(--el-bg-color); margin-bottom: 12px; overflow: hidden; }
.sidebar-heading { display: flex; align-items: center; justify-content: space-between; gap: 8px; padding: 9px 12px; background: var(--el-fill-color-light); border-bottom: 1px solid var(--el-border-color-lighter); }
.sidebar-heading > strong { border-left: 3px solid var(--el-color-primary); padding-left: 8px; }
.material-scope { padding: 0 12px; line-height: 1.6; }
.core-file { display: flex; align-items: flex-start; gap: 10px; padding: 12px; border-bottom: 1px solid var(--el-border-color-lighter); }
.core-file > .el-icon { color: var(--el-color-primary); flex: none; }
.core-file-content { min-width: 0; flex: 1; }
.core-file-content strong { display: block; font-weight: 500; overflow-wrap: anywhere; margin: 4px 0; }
.core-file-actions { display: flex; gap: 8px; }
.all-materials { display: flex; margin: 8px auto; }
.records-shortcuts > .el-button { display: flex; margin: 4px 8px; }
.material-preview { height: 100%; min-height: 400px; display: flex; flex-direction: column; }
.preview-filename { padding: 10px 12px 0; overflow-wrap: anywhere; }
.preview-selector { margin: 8px 12px; width: calc(100% - 24px); }
.material-preview > :deep(.protected-viewer-shell) { flex: 1; min-height: 0; overflow: auto; padding: 8px; }
.preview-navigation { display: flex; justify-content: space-between; padding: 8px 12px; border-top: 1px solid var(--el-border-color-lighter); }
@media(max-width: 1100px) { .detail-workspace.has-aside { grid-template-columns: minmax(0,1.4fr) minmax(280px,1fr); } }
@media(max-width: 800px) { .detail-workspace.has-aside,.detail-workspace.preview-expanded { grid-template-columns: minmax(0,1fr); } .detail-sidebar { position: static; padding-top: 0; } .certificate-summary { grid-template-columns: repeat(2,minmax(0,1fr)); } }


.registration-detail-page { background: var(--el-fill-color-lighter); border: 0; }
.registration-detail-page :deep(> .el-card__body) { padding: 0; }
.registration-certificate-detail { height: calc(100dvh - 135px); min-height: 520px; gap: 0; }
.detail-title { background: var(--el-bg-color); padding: 16px 20px 10px; align-items: center; }
.detail-title p { display: flex; gap: 12px; align-items: center; }
.heading-number { font-size: 13px; color: var(--el-text-color-regular); }
.certificate-summary { background: var(--el-bg-color); margin: 0; padding: 12px 20px 14px; }
.detail-navigation { flex: none; background: var(--el-bg-color); padding: 0 20px; }
.detail-navigation :deep(.el-tabs__header) { margin: 0; }
.detail-navigation :deep(.el-tabs__item) { height: 44px; font-size: 13px; }
.detail-navigation :deep(.el-tabs__content) { display: none; }
.detail-workspace { flex: 1; min-height: 0; align-items: stretch; padding: 12px; overflow: hidden; }
.detail-scroll { overflow: auto; min-height: 0; scrollbar-width: thin; padding-right: 2px; }
.file-filters { display: flex; gap: 10px; padding: 0 0 12px; }
.file-filters > .el-input { flex: 1; }
.file-filters > .el-select { width: 210px; }
.detail-sidebar { scrollbar-width: thin; }
@media(max-width:800px) { .registration-certificate-detail { height: auto; } .detail-workspace { overflow: visible; } .detail-scroll { overflow: visible; } .material-preview { height: 70vh; } }
.material-group-label { display: flex; justify-content: space-between; padding: 6px 12px; color: var(--el-text-color-secondary); font-size: 12px; background: var(--el-fill-color-lighter); }
</style>
