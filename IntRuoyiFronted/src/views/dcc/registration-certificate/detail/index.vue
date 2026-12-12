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
          <h2>{{ detail.certificateNo }}</h2>
          <p>{{ detail.ownerCompanyName }} / {{ detail.productName }}</p>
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
      <el-tabs
        v-model="activeTab"
        class="detail-tabs"
        data-testid="registration-certificate-detail-tabs"
      >
        <el-tab-pane label="基本资料" name="basic">
          <el-tabs
            v-model="activeBasicTab"
            type="card"
            class="basic-detail-tabs"
            data-testid="registration-certificate-basic-tabs"
          >
            <el-tab-pane label="证件信息" name="certificate">
              <el-card shadow="never" class="detail-card">
                <template #header>证件信息</template>
                <HistoricalApprovalDateSupplement
                  :detail="detail"
                  @saved="loadDetail"
                  @preview="openAttachmentPreview"
                />
                <el-descriptions :column="detailDescriptionColumns" border class="mb-16px">
                  <el-descriptions-item v-if="hasFactValue(detail.versionNo)" label="版本号"
                    >第 {{ detail.versionNo }} 版</el-descriptions-item
                  >
                  <el-descriptions-item v-if="hasFactValue(detail.classification)" label="分类">{{
                    displayText(detail.classification)
                  }}</el-descriptions-item>
                  <el-descriptions-item
                    v-if="parseFacts(detail.factsJson).certificateType === 'DOMESTIC' && hasFactValue(detail.firstObtainedDate)"
                    label="首次获证日"
                    >{{
                      formatRegistrationCertificateDate(detail.firstObtainedDate)
                    }}</el-descriptions-item
                  >
                  <el-descriptions-item
                    v-if="parseFacts(detail.factsJson).certificateType === 'FDA' && hasFactValue(detail.approvalDate)"
                    label="批准日"
                    >{{
                      formatRegistrationCertificateDate(detail.approvalDate)
                    }}</el-descriptions-item
                  >
                  <el-descriptions-item
                    v-if="parseFacts(detail.factsJson).certificateType === 'DOMESTIC' && hasFactValue(detail.effectiveDate)"
                    label="生效日"
                    >{{
                      formatRegistrationCertificateDate(detail.effectiveDate)
                    }}</el-descriptions-item
                  >
                  <el-descriptions-item
                    v-if="parseFacts(detail.factsJson).certificateType !== 'FDA' && hasFactValue(detail.expiryDate)"
                    :label="detail.status === 'OLD' ? '原有效期至' : '有效期至'"
                    >{{ formatRegistrationCertificateDate(detail.expiryDate) }}</el-descriptions-item
                  >
                  <el-descriptions-item v-if="hasFactValue(detail.projectCode)" label="项目代码">{{
                    displayText(detail.projectCode)
                  }}</el-descriptions-item>
                </el-descriptions>
                <el-form label-width="140px"
                  ><FactsFields
                    :model-value="parseFacts(detail.factsJson)"
                    :visual-state="detail.visualState"
                    :historical-record="detail.status === 'OLD'"
                    :hidden-fields="summaryFactFields"
                    hide-empty
                    hide-notes
                    readonly
                /></el-form>
              <ProductBindings v-if="certificateFacts?.ownProduct && !hasFactValue(certificateFacts?.projectProducts)"
                :certificate-id="detail.certificateId"
                :row-version="detail.rowVersion"
                :products="parseFacts(detail.factsJson).projectProducts ?? []"
                :editable="
                  detail.status === 'CURRENT' && !detail.hasPendingChange && !detail.hasPendingRenewal
                "
                @saved="loadDetail"
              />
              </el-card>
            </el-tab-pane>
            <el-tab-pane v-if="visibleBasicTabs.includes('production')" label="产品与生产信息" name="production">
              <el-card shadow="never" class="detail-card">
                <template #header>产品与生产信息</template>
                <el-descriptions :column="detailDescriptionColumns" border>
                  <el-descriptions-item v-if="hasFactValue(detail.registrantName)" label="注册人">{{
                    displayText(detail.registrantName)
                  }}</el-descriptions-item>
                  <el-descriptions-item v-if="hasFactValue(detail.selfProduction) || hasFactValue(detail.entrustedProduction)" label="生产方式">
                    <span v-if="hasFactValue(detail.selfProduction)">自产：{{ detail.selfProduction ? '是' : '否' }}</span>
                    <span v-if="hasFactValue(detail.entrustedProduction)" class="ml-12px">委托：{{ detail.entrustedProduction ? '是' : '否' }}</span>
                  </el-descriptions-item>
                  <el-descriptions-item v-if="hasFactValue(detail.modelSpecification)" label="型号规格">{{
                    displayText(detail.modelSpecification)
                  }}</el-descriptions-item>
                  <el-descriptions-item v-if="hasFactValue(detail.structureComposition)" label="结构组成">{{
                    displayText(detail.structureComposition)
                  }}</el-descriptions-item>
                  <el-descriptions-item v-if="hasFactValue(detail.intendedUse)" label="适用范围">{{
                    displayText(detail.intendedUse)
                  }}</el-descriptions-item>
                  <el-descriptions-item v-if="hasFactValue(detail.technicalRequirements)" label="技术要求">{{
                    displayText(detail.technicalRequirements)
                  }}</el-descriptions-item>
                  <el-descriptions-item v-if="hasFactValue(detail.residenceAddress)" label="住所">{{
                    displayText(detail.residenceAddress)
                  }}</el-descriptions-item>
                  <el-descriptions-item v-if="hasFactValue(detail.productionAddress)" label="生产地址">{{
                    displayText(detail.productionAddress)
                  }}</el-descriptions-item>
                </el-descriptions>
              </el-card>
            </el-tab-pane>
            <el-tab-pane v-if="visibleBasicTabs.includes('products')" label="关联产品" name="products">
              <ProductBindings
                :certificate-id="detail.certificateId"
                :row-version="detail.rowVersion"
                :products="parseFacts(detail.factsJson).projectProducts ?? []"
                :editable="
                  detail.status === 'CURRENT' && !detail.hasPendingChange && !detail.hasPendingRenewal
                "
                @saved="loadDetail"
              />
            </el-tab-pane>
            <el-tab-pane v-if="visibleBasicTabs.includes('enterprises')" label="受托生产企业" name="enterprises">
              <el-card class="detail-card" shadow="never">
                <template #header>受托生产企业</template>
                <div class="detail-enterprise-names">
                  {{ formatEntrustedEnterpriseNames(detail.entrustedEnterprisesJson) }}
                </div>
              </el-card>
            </el-tab-pane>
            <el-tab-pane v-if="visibleBasicTabs.includes('notes')" label="补充说明" name="notes">
              <el-card shadow="never" class="detail-card">
                <template #header>补充说明</template>
                <el-descriptions :column="1" border>
                  <el-descriptions-item v-if="hasFactValue(detail.remark)" label="备注"
                    ><div class="detail-remark">{{
                      displayText(detail.remark)
                    }}</div></el-descriptions-item
                  >
                  <el-descriptions-item v-if="hasFactValue(certificateFacts?.changeDescription)" label="变更描述"
                    ><div class="detail-remark">{{
                      displayText(parseFacts(detail.factsJson).changeDescription)
                    }}</div></el-descriptions-item
                  >
                  <el-descriptions-item v-if="hasFactValue(certificateFacts?.otherContentDescription)" label="其他内容说明"
                    ><div class="detail-remark">{{
                      displayText(parseFacts(detail.factsJson).otherContentDescription)
                    }}</div></el-descriptions-item
                  >
                </el-descriptions>
              </el-card>
            </el-tab-pane>
            <el-tab-pane v-if="visibleBasicTabs.includes('filing')" label="建档信息" name="filing">
              <el-card shadow="never" class="detail-card">
                <template #header>建档信息</template>
                <el-descriptions :column="detailDescriptionColumns" border>
                  <el-descriptions-item v-if="hasFactValue(detail.uploadOperatorName)" label="上传人">
                    {{ displayOperationName(detail.uploadOperatorName) }}
                  </el-descriptions-item>
                  <el-descriptions-item v-if="hasFactValue(detail.uploadedAt)" label="上传时间（北京时间）">
                    {{ formatRegistrationCertificateDateTime(detail.uploadedAt, '缺少正式记录') }}
                  </el-descriptions-item>
                  <el-descriptions-item v-if="hasFactValue(detail.uploadApproverName)" label="上传审批人">
                    {{ displayOperationName(detail.uploadApproverName) }}
                  </el-descriptions-item>
                  <el-descriptions-item v-if="hasFactValue(detail.uploadApprovedAt)" label="首次正式建档时间（北京时间）">
                    {{
                      formatRegistrationCertificateDateTime(detail.uploadApprovedAt, '缺少正式记录')
                    }}
                  </el-descriptions-item>
                </el-descriptions>
              </el-card>
            </el-tab-pane>
          </el-tabs>
        </el-tab-pane>
        <el-tab-pane v-if="visibleMainTabs.includes('files')" :label="`证件与附件（${attachmentCount}）`" name="files">
          <div class="detail-tab-content">
            <el-card v-if="attachmentCount || evidenceError" shadow="never" class="detail-card">
              <template #header>证件与附件</template>
              <el-descriptions v-if="detail.registrationFileId && detail.registrationFileName" :column="1" border>
                <el-descriptions-item label="注册证文件">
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
              <el-table v-if="otherAttachments.length" :data="otherAttachments" border class="mt-12px" empty-text="暂无其他附件">
                <el-table-column prop="originalName" label="文件" min-width="220" />
                <el-table-column prop="materialLabel" label="材料类型" min-width="150" />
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
            <SupportingDocumentPanel
              v-if="detail.status === 'CURRENT'"
              :certificate-id="detail.certificateId"
              :version-id="detail.versionId"
              :certificate-type="parseFacts(detail.factsJson).certificateType"
              :visual-state="detail.visualState"
              @uploaded="loadDetail"
            />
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
        </el-tab-pane>
        <el-tab-pane v-if="visibleMainTabs.includes('approvals')" :label="`审批申请（${approvalCount}） / 字段快照（${snapshotCount}）`" name="approvals">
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
        </el-tab-pane>
        <el-tab-pane v-if="visibleMainTabs.includes('renewals')" :label="`延续记录（${renewalHistory.length}）`" name="renewals">
          <el-card
            class="detail-card"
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
                      <strong v-if="item.versionNo">第 {{ item.versionNo }} 版</strong>
                      <strong v-else class="renewal-history__missing">版本信息缺失</strong>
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
        </el-tab-pane>
        <el-tab-pane v-if="visibleMainTabs.includes('changes')" :label="`变更记录（${changeHistory.length}）`" name="changes">
          <div class="detail-tab-content">
            <el-card
              class="detail-card"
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
                        <strong>{{ formatChangeStatus(item.changeStatus, item.eventType) }}</strong>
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
                    <div
                      v-for="changeItem in item.items"
                      :key="changeItem.itemType"
                      class="change-history__value"
                    >
                      <strong>{{
                        formatRegistrationCertificateChangeType(changeItem.itemType)
                      }}</strong>
                      <div class="change-history__snapshot">
                        <strong>变更前</strong>
                        <div>{{
                          formatRegistrationCertificateChangeValue(
                            changeItem.itemType,
                            changeItem.beforeValueJson
                          )
                        }}</div>
                      </div>
                      <div class="change-history__snapshot">
                        <strong>变更后</strong>
                        <div>{{
                          formatRegistrationCertificateChangeValue(
                            changeItem.itemType,
                            changeItem.afterValueJson
                          )
                        }}</div>
                      </div>
                    </div>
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
            <ChangeConfirmationsPanel :certificate-id="detail.certificateId" @state-changed="confirmationState = $event" />
          </div>
        </el-tab-pane>
      </el-tabs>
    </div>

    <Dialog
      v-model="previewDialogVisible"
      :title="selectedPreviewTitle || '注册证附件在线查看'"
      width="min(1120px, 94vw)"
      destroy-on-close
    >
      <ProtectedPdfViewer
        v-if="selectedPreviewSource"
        :preview-source="selectedPreviewSource"
        title="附件在线查看"
      />
      <el-empty v-else description="暂无可在线查看的附件" />
    </Dialog>
  </ContentWrap>
</template>

<script setup lang="ts">
import HistoricalApprovalDateSupplement from './HistoricalApprovalDateSupplement.vue'
import ProductBindings from '../components/ProductBindings.vue'
import FactsFields from '../shared/FactsFields.vue'
import EvidencePanel from '../history/EvidencePanel.vue'
import SupportingDocumentPanel from '../supporting-document/SupportingDocumentPanel.vue'
import { parseFacts, hasFactValue } from '../shared/facts'
import { formatRegistrationCertificateChangeType, formatRegistrationCertificateChangeValue } from '../shared/changeDisplay'
import ChangeConfirmationsPanel from '../components/ChangeConfirmationsPanel.vue'
import RequestDetailPanel from '../approval/RequestDetailPanel.vue'
import { computed, onActivated, onBeforeUnmount, onMounted, ref, watch } from 'vue'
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
  formatEntrustedEnterpriseNames,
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
const message = useMessage()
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
const summaryFactFields = computed(() => {
  if (!detail.value) return []
  const type = parseFacts(detail.value.factsJson).certificateType
  return [
    'classification',
    'expiryDate',
    ...(type === 'DOMESTIC'
      ? ['firstObtainedDate', 'effectiveDate']
      : type === 'FDA'
        ? ['approvalDate']
        : [])
  ]
})
type EvidenceAttachment = {
  id: number | string
  originalName: string
  fileKind: string
  materialLabel: string
}
const activeTab = ref('basic')
const activeBasicTab = ref('certificate')
const approvalCount = ref(0)
const evidenceAttachments = ref<EvidenceAttachment[]>([])
const evidenceError = ref('')
const evidenceLoaded = ref(false)
const snapshotCount = ref(0)
const confirmationState = ref({ loading: true, count: 0, error: '' })
const certificateFacts = computed(() => detail.value ? parseFacts(detail.value.factsJson) : undefined)
const visibleBasicTabs = computed(() => {
  if (!detail.value || !certificateFacts.value) return ['certificate']
  const data = detail.value
  const facts = certificateFacts.value
  const tabs = ['certificate']
  if (['registrantName','selfProduction','entrustedProduction','modelSpecification','structureComposition','intendedUse','technicalRequirements','residenceAddress','productionAddress'].some(key => hasFactValue(data[key]))) tabs.push('production')
  if (facts.ownProduct && hasFactValue(facts.projectProducts)) tabs.push('products')
  if (hasFactValue(formatEntrustedEnterpriseNames(data.entrustedEnterprisesJson, ''))) tabs.push('enterprises')
  if ([data.remark, facts.changeDescription, facts.otherContentDescription].some(hasFactValue)) tabs.push('notes')
  if ([data.uploadOperatorName, data.uploadedAt, data.uploadApproverName, data.uploadApprovedAt].some(hasFactValue)) tabs.push('filing')
  return tabs
})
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
          : `延续注册证文件${item.versionNo ? '（第 ' + item.versionNo + ' 版）' : ''}`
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
const attachmentCount = computed(
  () => otherAttachments.value.length + (detail.value?.registrationFileId ? 1 : 0)
)
watch(
  [routeCertificateId, accessRequestId, detailVersionId, viewMode, routeDownloadFileId],
  () => {
    activeBasicTab.value = 'certificate'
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
const viewportWidth = ref(typeof window === 'undefined' ? 1024 : window.innerWidth)
const detailDescriptionColumns = computed(() => viewportWidth.value <= 720 ? 1 : 2)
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
watch([visibleMainTabs, visibleBasicTabs, loading], ([mainTabs, basicTabs]) => {
  if (!detail.value || loading.value) return
  if (!mainTabs.includes(activeTab.value)) activeTab.value = 'basic'
  if (!basicTabs.includes(activeBasicTab.value)) activeBasicTab.value = 'certificate'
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

const openAttachmentPreview = (businessFileId: number | string, fileName: string) => {
  attachmentActionError.value = ''
  selectedPreviewSource.value = buildDccRegistrationCertificatePreviewSource(businessFileId)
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
      label: detail.value.status === 'OLD' ? '失效注册证文件' : '注册证文件'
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
        label: item.versionNo ? `延续注册证文件（第 ${item.versionNo} 版）` : '延续注册证文件'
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
  previewDialogVisible.value = false
  selectedPreviewSource.value = null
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

const updateViewportWidth = () => {
  viewportWidth.value = window.innerWidth
}

onMounted(() => {
  window.addEventListener('resize', updateViewportWidth)
})

onBeforeUnmount(() => {
  ++detailLoadVersion
  window.removeEventListener('resize', updateViewportWidth)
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

.renewal-history__item {
  padding: 4px 0 8px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.renewal-history__item + .renewal-history__item {
  padding-top: 8px;
}

.renewal-history__item:last-child {
  padding-bottom: 4px;
  border-bottom: 0;
}

.renewal-history__version {
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.renewal-history__version strong {
  color: var(--el-text-color-primary);
  font-size: 16px;
}

.renewal-history__version span,
.renewal-history__section-label,
.renewal-history__parameters dt,
.renewal-history__audit dt,
.renewal-history__file-label {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.renewal-history__missing {
  color: var(--el-color-danger) !important;
}

.renewal-history__section-label {
  margin: 8px 0;
}

.renewal-history__parameters,
.renewal-history__audit {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px 16px;
  margin: 0;
}

.renewal-history__parameters div,
.renewal-history__audit div {
  min-width: 0;
}

.renewal-history__parameters dt,
.renewal-history__parameters dd,
.renewal-history__audit dt,
.renewal-history__audit dd {
  margin: 0;
}

.renewal-history__parameters dd,
.renewal-history__audit dd {
  margin-top: 4px;
  color: var(--el-text-color-primary);
  line-height: 22px;
  overflow-wrap: anywhere;
}

.renewal-history__file {
  min-height: 36px;
  gap: 8px;
  padding: 8px 12px;
  margin-top: 8px;
  background: var(--el-fill-color-light);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 4px;
}

.renewal-history__file-name {
  min-width: 0;
  color: var(--el-text-color-primary);
  overflow-wrap: anywhere;
}

.change-history {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.change-history__item {
  padding-bottom: 8px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.change-history__item:last-child {
  padding-bottom: 0;
  border-bottom: 0;
}

.change-history__heading,
.change-history__heading > div {
  display: flex;
  align-items: center;
  gap: 8px;
}

.change-history__heading {
  justify-content: space-between;
}

.change-history__muted,
.change-history__section-label,
.change-history__facts dt {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.change-history__facts {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px 16px;
  margin: 8px 0 0;
}

.change-history__facts div,
.change-history__facts dt,
.change-history__facts dd {
  min-width: 0;
  margin: 0;
}

.change-history__facts dd {
  margin-top: 4px;
  overflow-wrap: anywhere;
}

.change-history__section-label {
  margin: 8px 0;
}

.change-history__items {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.change-history__value {
  display: grid;
  grid-template-columns: 120px minmax(0, 1fr) minmax(0, 1fr);
  gap: 10px;
  padding: 8px 12px;
  background: var(--el-fill-color-light);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 4px;
}

.change-history__snapshot,
.change-history__file-name {
  overflow-wrap: anywhere;
}

.change-history__snapshot > div {
  white-space: pre-wrap;
}

.change-history__file {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  min-height: 36px;
  padding: 8px 12px;
  margin-top: 8px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 4px;
}

.change-history__file-name {
  flex: 1 1 320px;
  min-width: 0;
  color: var(--el-text-color-primary);
}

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
</style>
