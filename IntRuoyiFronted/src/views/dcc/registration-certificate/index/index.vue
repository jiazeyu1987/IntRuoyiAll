<template>
  <ContentWrap class="registration-certificate-page" data-testid="registration-certificate-read-page">
    <el-tabs
      v-model="activeTab"
      data-testid="registration-certificate-tabs"
      @tab-change="handleTabChange"
    >
      <el-tab-pane name="current" label="注册证">
        <div data-testid="registration-certificate-current-tab">
          <CategoryFilters v-model:query="queryParams" @search="submitCurrentFilters"/>
          <el-alert v-if="currentQueryError" :title="currentQueryError" type="error" show-icon :closable="false" class="mb-12px" />
          <UnifiedListTemplate
            class="registration-certificate-current-list"
            :table-key="CURRENT_TABLE_KEY"
            :query-model="queryParams"
            label-width="82px"
            query-form-test-id="registration-certificate-current-filter-form"
            :filter-definitions="currentQuickFilterDefinitions"
            :quick-filter-state="currentQuickFilter.state"
            :selected-filter-definition="currentQuickFilter.selectedDefinition.value"
            :operator-options="currentQuickFilter.operatorOptions.value"
            :columns="currentColumns"
            :column-saving="currentColumnSaving"
            :show-column-reset="false"
            :total="total"
            single-line-toolbar
            v-model:page="queryParams.pageNo"
            v-model:limit="queryParams.pageSize"
            @update:quick-filter-state="currentQuickFilter.updateState"
            @quick-filter-query="currentQuickFilter.applyQuickFilter"
            @column-change="saveCurrentColumnConfig"
            @pagination="loadCurrentPagination"
            v-model:sort-state="currentSortState"
            @sort-change="handleCurrentSortChange"
            server-filter
            :server-filter-query="loadPage"
            :server-filter-applied-filters="appliedExportQuery.listFilters"
            :server-filter-query-version="() => currentRequest.generation.value"
            :server-filter-reset="resetCurrentQuery"
            :column-filter-definitions="listColumnFilterDefinitions0"
          >
            <template #actions>
              <el-button v-hasPermi="['dcc:registration-certificate:config:query']" @click="configRouter.push({ name: 'DccRegistrationCertificateConfig' })">注册证配置</el-button>
              <el-button
                v-hasPermi="['dcc:registration-certificate:config:query']"
                @click="openReminderConfig"
              >
                <Icon icon="ep:bell" class="mr-5px" />通知设置
              </el-button>
              <WorkbookImport
                v-if="canBatchImportRegistrationWorkbook"
                @imported="loadPage"
              />
              <ExcelExportButton
                v-if="canBatchExportRegistrationCertificates"
                :filter-definitions="currentQuickFilterDefinitions"
                :query="appliedExportQuery"
                :draft="queryParams"
                :record-ids="selectedCertificates.map(row => row.versionId)"
                :total="total"
                :disabled-reason="exportDisabledReason"
              />
              <el-button v-if="canUploadRegistrationCertificate" type="primary" @click="openUploadDialog">
                <Icon icon="ep:upload" class="mr-5px" />上传注册证
              </el-button>
              <el-button
                v-if="canDeleteRegistrationCertificate"
                type="danger"
                :disabled="selectedCurrentPage.length === 0 || loading"
                :loading="deletingCertificate"
                @click="handleDeleteCertificate()"
              >
                <Icon icon="ep:delete" class="mr-5px" />删除
              </el-button>
            </template>

            <template #table="{ resolveRows, sortColumnAttrs, handleSortChange: handleTemplateSortChange }">
              <div class="registration-certificate-current-table-scroll-region">
                <el-table
                  ref="currentTableRef"
                  v-loading="loading || deletingCertificate"
                  class="registration-certificate-current-table"
                  data-user-table-column-explicit
                  :data-user-table-key="CURRENT_TABLE_KEY"
                  :data="resolveRows(list)"
                  :row-class-name="({ row }) => row.expired ? 'certificate-expired' : row.reminderColor === 'BRIGHT' ? 'certificate-reminder-bright' : row.reminderColor === 'LIGHT' ? 'certificate-reminder-light' : ''"
                  height="100%"
                  border
                  :stripe="true"
                  :show-overflow-tooltip="true"
                  scrollbar-always-on
                  row-key="versionId"
                  @header-dragend="handleCurrentHeaderDragend"
                  @sort-change="handleTemplateSortChange"
                  @selection-change="handleCertificateSelectionChange"
                >
                <el-table-column type="selection" :reserve-selection="true" width="55" fixed="left" />
                <el-table-column
                  v-if="isCurrentColumnVisible('certificateType')"
                  label="注册证类型"
                  prop="certificateType"
                  :width="getCurrentColumnWidthString('certificateType', 120)"
                >
                  <template #default="{ row }">
                    {{ formatListCertificateType(row.factsJson) }}
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="isCurrentColumnVisible('certificateNo')"
                  label="注册证编号"
                  prop="certificateNo"
                  :min-width="getCurrentColumnMinWidthString('certificateNo', 180)"
                  :width="getCurrentColumnWidthString('certificateNo')"
                  v-bind="sortColumnAttrs('certificateNo')"
                />
                <el-table-column
                  v-if="isCurrentColumnVisible('productName')"
                  label="产品"
                  prop="productName"
                  :min-width="getCurrentColumnMinWidthString('productName', 180)"
                  :width="getCurrentColumnWidthString('productName')"
                  v-bind="sortColumnAttrs('productName')"
                >
                  <template #default="{ row }">
                    {{ row.productName }}
                    <el-tag v-if="row.historicalImport" size="small">历史导入</el-tag>
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="isCurrentColumnVisible('ownerCompanyName')"
                  label="所属公司"
                  prop="ownerCompanyName"
                  :min-width="getCurrentColumnMinWidthString('ownerCompanyName', 180)"
                  :width="getCurrentColumnWidthString('ownerCompanyName')"
                  v-bind="sortColumnAttrs('ownerCompanyName')"
                />
                <el-table-column
                  v-if="isCurrentColumnVisible('status')"
                  label="状态"
                  prop="status"
                  align="center"
                  :width="getCurrentColumnWidthString('status', 130)"
                  v-bind="sortColumnAttrs('status')"
                >
                  <template #default="{ row }">
                    <el-tag :type="getRegistrationCertificateStatusTagType(row.status, row.visualState, row.expiryDate)">
                      {{ formatRegistrationCertificateStatus(row.status, row.visualState, row.expiryDate) }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="queryParams.certificateType !== 'FDA' && (!list.length || list.some(row => parseFacts(row.factsJson).certificateType !== 'FDA')) && isCurrentColumnVisible('expiryDate')"
                  label="有效期至"
                  prop="expiryDate"
                  :width="getCurrentColumnWidthString('expiryDate', 120)"
                  v-bind="sortColumnAttrs('expiryDate')"
                >
                  <template #default="{ row }">
                    {{ parseFacts(row.factsJson).certificateType === 'FDA' ? '不适用' : formatRegistrationCertificateDate(row.expiryDate) }}
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="isCurrentColumnVisible('reminder')"
                  label="提醒状态"
                  prop="reminder"
                  :width="getCurrentColumnWidthString('reminder', 120)"
                  v-bind="sortColumnAttrs('reminder')"
                >
                  <template #default="{ row }">
                    <el-tag :type="getRegistrationCertificateReminderTagType(row.reminderColor, row.expiryDate)">
                      {{ formatRegistrationCertificateReminder(row.visualState, row.expiryDate) }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="isCurrentColumnVisible('classification')"
                  label="分类"
                  prop="classification"
                  :min-width="getCurrentColumnMinWidthString('classification', 110)"
                  :width="getCurrentColumnWidthString('classification')"
                  v-bind="sortColumnAttrs('classification')"
                />
                <el-table-column
                  v-if="isCurrentColumnVisible('projectCode')"
                  label="实际项目代码"
                  prop="projectCode"
                  :min-width="getCurrentColumnMinWidthString('projectCode', 150)"
                  :width="getCurrentColumnWidthString('projectCode')"
                  v-bind="sortColumnAttrs('projectCode')"
                />
                <el-table-column
                  v-if="isCurrentColumnVisible('hasProjectCode')"
                  label="项目代码"
                  prop="hasProjectCode"
                  align="center"
                  :width="getCurrentColumnWidthString('hasProjectCode', 110)"
                  v-bind="sortColumnAttrs('hasProjectCode')"
                >
                  <template #default="{ row }">
                    <el-tag :type="getMissingMarkerTagType(row.hasProjectCode)">
                      {{ formatMissingMarker(row.hasProjectCode) }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="isCurrentColumnVisible('versionNo')"
                  label="版本"
                  prop="versionNo"
                  align="center"
                  :width="getCurrentColumnWidthString('versionNo', 90)"
                  v-bind="sortColumnAttrs('versionNo')"
                />
                <el-table-column
                  v-if="isCurrentColumnVisible('approvalDate')"
                  label="批准日"
                  prop="approvalDate"
                  :width="getCurrentColumnWidthString('approvalDate', 120)"
                  v-bind="sortColumnAttrs('approvalDate')"
                >
                  <template #default="{ row }">
                    {{ formatRegistrationCertificateDate(row.approvalDate) }}
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="isCurrentColumnVisible('effectiveDate')"
                  label="生效日"
                  prop="effectiveDate"
                  :width="getCurrentColumnWidthString('effectiveDate', 120)"
                  v-bind="sortColumnAttrs('effectiveDate')"
                >
                  <template #default="{ row }">
                    {{ formatRegistrationCertificateDate(row.effectiveDate) }}
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="isCurrentColumnVisible('hasRegistrationFile')"
                  label="注册证文件"
                  prop="hasRegistrationFile"
                  align="center"
                  :width="getCurrentColumnWidthString('hasRegistrationFile', 120)"
                  v-bind="sortColumnAttrs('hasRegistrationFile')"
                >
                  <template #default="{ row }">
                    <el-tag :type="getMissingMarkerTagType(row.hasRegistrationFile)">
                      {{ formatMissingMarker(row.hasRegistrationFile) }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="isCurrentColumnVisible('remark')"
                  label="备注"
                  prop="remark"
                  :min-width="getCurrentColumnMinWidthString('remark', 220)"
                  :width="getCurrentColumnWidthString('remark')"
                  v-bind="sortColumnAttrs('remark')"
                />
                <el-table-column
                  v-if="isCurrentColumnVisible('actions')"
                  label="操作"
                  align="center"
                  fixed="right"
                  :width="getCurrentColumnWidthString('actions', 270)"
                >
                  <template #default="{ row }">
                    <div class="registration-certificate-row-actions registration-certificate-row-actions--compact">
                      <el-button v-if="row.status === 'CURRENT' && canChangeRegistrationCertificate" link type="primary"
                        :disabled="row.hasPendingChange || row.hasPendingRenewal" @click="selectedModifyId=row.certificateId;showModifyDialog=true">修改</el-button>
                      <el-button link type="primary" @click="openDetail(row.certificateId, row.versionId)">
                        详情
                      </el-button>
                      <el-button
                        v-if="row.status === 'CURRENT' && parseFacts(row.factsJson).certificateType !== 'FDA' && canRenewRegistrationCertificate"
                        link
                        type="primary"
                        @click="openRenewalDialog(row)"
                      >
                        延续
                      </el-button>
                      <el-button
                        v-if="row.status === 'CURRENT' && row.hasPendingChange === false && canChangeRegistrationCertificate"
                        link
                        type="primary"
                        @click="openChange(row)"
                      >
                        变更
                      </el-button>
                      <el-button
                        v-if="canDeleteRegistrationCertificate"
                        link
                        type="danger"
                        :disabled="deletingCertificate || row.hasPendingChange || row.hasPendingRenewal"
                        @click="handleDeleteCertificate(row)"
                      >删除</el-button>
                    </div>
                  </template>
                </el-table-column>
                </el-table>
              </div>
            </template>
          </UnifiedListTemplate>
        </div>
      </el-tab-pane>

      <el-tab-pane name="old" label="老证">
        <div data-testid="registration-certificate-old-index">
          <el-alert v-if="oldQueryError" :title="oldQueryError" type="error" show-icon :closable="false" class="mb-12px" />
          <UnifiedListTemplate
            :table-key="OLD_TABLE_KEY"
            :query-model="oldQueryParams"
            label-width="82px"
            query-form-test-id="registration-certificate-old-filter-form"
            :filter-definitions="oldQuickFilterDefinitions"
            :quick-filter-state="oldQuickFilter.state"
            :selected-filter-definition="oldQuickFilter.selectedDefinition.value"
            :operator-options="oldQuickFilter.operatorOptions.value"
            :columns="oldColumns"
            :column-saving="oldColumnSaving"
            :show-column-reset="false"
            :total="oldTotal"
            v-model:page="oldQueryParams.pageNo"
            v-model:limit="oldQueryParams.pageSize"
            @update:quick-filter-state="oldQuickFilter.updateState"
            @quick-filter-query="oldQuickFilter.applyQuickFilter"
            @column-change="saveOldColumnConfig"
            @pagination="loadOldIndexPage"
            v-model:sort-state="oldSortState"
            @sort-change="handleOldSortChange"
            server-filter
            :server-filter-query="loadOldIndexPage"
            :column-filter-definitions="listColumnFilterDefinitions1"
          >
            <template #table="{ resolveRows, sortColumnAttrs, handleSortChange: handleTemplateSortChange }">
              <el-table
                v-loading="oldLoading"
                data-user-table-column-explicit
                :data-user-table-key="OLD_TABLE_KEY"
                :data="resolveRows(oldList)"
                border
                :stripe="true"
                :show-overflow-tooltip="true"
                row-key="versionId"
                @header-dragend="handleOldHeaderDragend"
                @sort-change="handleTemplateSortChange"
              >
                <el-table-column
                  v-if="isOldColumnVisible('certificateNo')"
                  label="注册证编号"
                  prop="certificateNo"
                  :min-width="getOldColumnMinWidthString('certificateNo', 180)"
                  :width="getOldColumnWidthString('certificateNo')"
                  v-bind="sortColumnAttrs('certificateNo')"
                />
                <el-table-column
                  v-if="isOldColumnVisible('ownerCompanyName')"
                  label="所属公司"
                  prop="ownerCompanyName"
                  :min-width="getOldColumnMinWidthString('ownerCompanyName', 180)"
                  :width="getOldColumnWidthString('ownerCompanyName')"
                  v-bind="sortColumnAttrs('ownerCompanyName')"
                />
                <el-table-column
                  v-if="isOldColumnVisible('productName')"
                  label="产品"
                  prop="productName"
                  :min-width="getOldColumnMinWidthString('productName', 180)"
                  :width="getOldColumnWidthString('productName')"
                  v-bind="sortColumnAttrs('productName')"
                />
                <el-table-column
                  v-if="isOldColumnVisible('classification')"
                  label="分类"
                  prop="classification"
                  :min-width="getOldColumnMinWidthString('classification', 110)"
                  :width="getOldColumnWidthString('classification')"
                  v-bind="sortColumnAttrs('classification')"
                />
                <el-table-column
                  v-if="isOldColumnVisible('versionNo')"
                  label="版本"
                  prop="versionNo"
                  align="center"
                  :width="getOldColumnWidthString('versionNo', 90)"
                  v-bind="sortColumnAttrs('versionNo')"
                />
                <el-table-column
                  v-if="isOldColumnVisible('status')"
                  label="状态"
                  prop="status"
                  align="center"
                  :width="getOldColumnWidthString('status', 130)"
                  v-bind="sortColumnAttrs('status')"
                >
                  <template #default="{ row }">
                    <el-tag :type="getRegistrationCertificateStatusTagType(row.status, row.visualState, row.expiryDate)">
                      {{ row.status === 'OLD' ? '已被替换，原有效期至 ' + formatRegistrationCertificateDate(row.expiryDate) : formatRegistrationCertificateStatus(row.status, row.visualState, row.expiryDate) }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="oldQueryParams.certificateType !== 'FDA' && isOldColumnVisible('expiryDate')"
                  label="原有效期至"
                  prop="expiryDate"
                  :width="getOldColumnWidthString('expiryDate', 140)"
                  v-bind="sortColumnAttrs('expiryDate')"
                >
                  <template #default="{ row }">
                    {{ row.certificateType === 'FDA' ? '不适用' : formatRegistrationCertificateDate(row.expiryDate) }}
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="isOldColumnVisible('actions')"
                  label="操作"
                  align="center"
                  fixed="right"
                  :width="getOldColumnWidthString('actions', 140)"
                >
                  <template #default="{ row }">
                    <div class="registration-certificate-row-actions registration-certificate-row-actions--compact registration-certificate-row-actions--old-manager-view">
                      <el-button link type="primary" @click="openOldDetail(row.certificateId, row.versionId)">
                        查看
                      </el-button>
                      <el-button v-hasPermi="['dcc:registration-certificate:access-request:create']" link type="primary" :loading="requestingOldAccessId === String(row.certificateId)" :disabled="!!requestingOldAccessId" @click="requestOldAccess(row.certificateId)">申请查看</el-button>
                    </div>
                  </template>
                </el-table-column>
              </el-table>
            </template>
          </UnifiedListTemplate>
        </div>
      </el-tab-pane>

      <el-tab-pane
        v-if="canRunRegistrationCertificateBusinessTimeSimulation"
        name="test"
        label="注册测试"
      >
        <div
          class="registration-certificate-test-tab"
          data-testid="registration-certificate-test-tab"
        >
          <el-alert type="warning" :closable="false" show-icon title="此操作会实际处理当前租户所有符合条件的注册证，影响共享数据。">
            按所选业务日期检查到期办理任务、启用到期的新版本，并按通知配置生成和发送提醒。
            运行结果显示在下方；请在当前证、老证及办理任务中核对业务变化。
          </el-alert>
          <div class="registration-certificate-business-time-controls">
            <el-date-picker
              v-model="businessTimeSimulationDate"
              clearable
              data-testid="registration-certificate-business-date"
              format="YYYY-MM-DD"
              placeholder="选择模拟日期"
              type="date"
              value-format="YYYY-MM-DD"
            />
            <el-button
              :disabled="!businessTimeSimulationDate"
              :loading="businessTimeSimulationRunning"
              type="primary"
              data-testid="registration-certificate-simulate-daily-run"
              @click="runBusinessTimeSimulation"
            >
              触发每日任务
            </el-button>
          </div>
          <div
            v-if="businessTimeSimulationResult"
            class="registration-certificate-business-time-result"
          >
            {{ businessTimeSimulationResult }}
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane v-if="canUploadRegistrationCertificate || canChangeRegistrationCertificate" name="applications" label="我的上传申请"><MyApplications v-if="activeTab==='applications'"/></el-tab-pane>
    </el-tabs>
  </ContentWrap>

  <RegistrationCertificateUploadDialog
    data-testid="registration-certificate-upload-dialog"
    v-model="showUploadDialog"
    @saved="handleUploadSaved"
  />
  <RegistrationCertificateRenewalDialog
    v-model="showRenewalDialog"
    :certificate="selectedRenewalCertificate"
    @saved="handleRenewalSaved"
  />
  <RegistrationCertificateChangeDialog
    v-model="showChangeDialog"
    :certificate="selectedChangeCertificate"
    @saved="handleChangeSaved"
  />
  <ModifyDialog v-model="showModifyDialog" :certificate-id="selectedModifyId" @saved="loadPage" />
  <RegistrationCertificateReminderConfigDialog ref="reminderConfigDialogRef" />
</template>

<script setup lang="ts">
import type { ListColumnFilterDefinition } from '@/hooks/web/useListColumnFilter'
import { useLatestListRequest } from '@/hooks/web/useServerListFilter'

import { parseFacts } from '../shared/facts'
import CategoryFilters from '../shared/CategoryFilters.vue'
import { formatListCertificateType } from '../shared/listDisplay'
import ModifyDialog from '../modify/ModifyDialog.vue'
import MyApplications from '../upload/MyApplications.vue'
const configRouter = useRouter()
import { computed, onActivated, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useRoute, useRouter } from 'vue-router'
import {
  deleteRegistrationCertificate,
  submitRegistrationCertificateAccessRequest,
  getRegistrationCertificateOldIndexPage,
  getRegistrationCertificatePage,
  simulateRegistrationCertificateBusinessTimeDailyRun,
  type DccRegistrationCertificateOldIndexItemVO,
  type DccRegistrationCertificatePageItemVO,
  type DccRegistrationCertificatePageReqVO,
  type RegistrationCertificateSortField
} from '@/api/dcc/registrationCertificate'
import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import {
  useTableQuickFilter,
  type TableQuickFilterDefinition
} from '@/hooks/web/useTableQuickFilter'
import {
  useUserTableColumns,
  type UserTableColumnDefinition
} from '@/hooks/web/useUserTableColumns'
import WorkbookImport from '../historical-import/WorkbookImport.vue'
import ExcelExportButton from './ExcelExportButton.vue'
import { cloneExportQuery, exportQueryKey } from './exportScope'
import RegistrationCertificateUploadDialog from '../upload/UploadDialog.vue'
import { getRegistrationCertificateQueryError } from '../shared/queryValidation'
import RegistrationCertificateRenewalDialog from '../renewal/RenewalDialog.vue'
import RegistrationCertificateChangeDialog from '../change/ChangeDialog.vue'
import RegistrationCertificateReminderConfigDialog from '../config/ReminderConfigDialog.vue'
import { checkPermi, checkRole } from '@/utils/permission'
import { useUserStore } from '@/store/modules/user'
import { createSecureUuid } from '@/utils/uuid'
import {
  REGISTRATION_CERTIFICATE_REMINDER_FILTER_OPTIONS,
  REGISTRATION_CERTIFICATE_STATUS_OPTIONS,
  formatMissingMarker,
  formatRegistrationCertificateDate,
  formatRegistrationCertificateReminder,
  formatRegistrationCertificateStatus,
  getMissingMarkerTagType,
  getRegistrationCertificateReminderTagType,
  getRegistrationCertificateStatusTagType
} from '../shared/state'

defineOptions({ name: 'DccRegistrationCertificateIndex' })

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()
const REGISTRATION_CERTIFICATE_ROUTE_PATH = '/mdm/registration-certificate'
const REGISTRATION_CERTIFICATE_MANAGER_ROLE = 'dcc_registration_certificate_approver'
const canDeleteRegistrationCertificate = computed(() =>
  userStore.getRoles.includes(REGISTRATION_CERTIFICATE_MANAGER_ROLE) &&
  checkPermi(['dcc:registration-certificate:delete'])
)
const canBatchImportRegistrationWorkbook = computed(() =>
  userStore.getRoles.includes(REGISTRATION_CERTIFICATE_MANAGER_ROLE) &&
  checkPermi(['dcc:registration-certificate:historical-import:workbook'])
)
const canBatchExportRegistrationCertificates = computed(() =>
  userStore.getRoles.includes(REGISTRATION_CERTIFICATE_MANAGER_ROLE) &&
  checkPermi(['dcc:registration-certificate:export'])
)

const isRegistrationCertificateRoute = () => route.path === REGISTRATION_CERTIFICATE_ROUTE_PATH

const activeTab = ref<'current' | 'old' | 'test' | 'applications'>('current')
const currentRequest = useLatestListRequest()
const oldRequest = useLatestListRequest()
const currentQueryError = ref('')
const oldQueryError = ref('')
const loading = currentRequest.loading
const oldLoading = oldRequest.loading
const list = ref<DccRegistrationCertificatePageItemVO[]>([])
const selectedCertificates = ref<DccRegistrationCertificatePageItemVO[]>([])
const selectedCurrentPage = computed(() => {
  const ids = new Set(list.value.map(row => String(row.versionId)))
  return selectedCertificates.value.filter(row => ids.has(String(row.versionId)))
})
const currentTableRef = ref<{ clearSelection: () => void }>()
const currentQuerySucceeded = ref(false)
const appliedExportQuery = ref<DccRegistrationCertificatePageReqVO>({})
let submittedFilterKey = ''
const exportDisabledReason = computed(() => loading.value ? '正在查询'
  : currentQueryError.value || !currentQuerySucceeded.value ? '查询失败，请重新查询'
  : total.value === 0 ? '暂无可导出数据' : '')
const deletingCertificate = ref(false)
const message = useMessage()
const handleCertificateSelectionChange = (rows: DccRegistrationCertificatePageItemVO[]) => {
  selectedCertificates.value = [...new Map(rows.map(row => [String(row.versionId), row])).values()]
}
const oldList = ref<DccRegistrationCertificateOldIndexItemVO[]>([])
const total = ref(0)
const oldTotal = ref(0)
const showUploadDialog = ref(false)
const showRenewalDialog = ref(false)
const selectedRenewalCertificate = ref<DccRegistrationCertificatePageItemVO>()
const showModifyDialog = ref(false)
const selectedModifyId = ref<number|string>()
const showChangeDialog = ref(false)
const selectedChangeCertificate = ref<DccRegistrationCertificatePageItemVO>()
const reminderConfigDialogRef = ref<InstanceType<typeof RegistrationCertificateReminderConfigDialog>>()
const CURRENT_TABLE_KEY = 'dcc.registrationCertificate.current.attributeModificationV2'
const OLD_TABLE_KEY = 'dcc.registrationCertificate.old.unifiedViewActionV1'

type RegistrationCertificatePageQuery = DccRegistrationCertificatePageReqVO &
  Required<Pick<PageParam, 'pageNo' | 'pageSize'>> & { listFilters?: string }
type RegistrationCertificateSortOrder = 'ascending' | 'descending' | null
type RegistrationCertificateSortState = {
  key?: string
  prop?: string
  order?: RegistrationCertificateSortOrder
}
type RegistrationCertificateSortChange = RegistrationCertificateSortState & {
  column?: unknown
}

const queryParams = reactive<RegistrationCertificatePageQuery>({ pageNo: 1, pageSize: 10, listFilters: undefined as string | undefined })
const oldQueryParams = reactive<RegistrationCertificatePageQuery>({ pageNo: 1, pageSize: 10, listFilters: undefined as string | undefined })
const currentSortState = ref<RegistrationCertificateSortState>({})
const oldSortState = ref<RegistrationCertificateSortState>({})
const canUploadRegistrationCertificate = computed(() =>
  checkPermi(['dcc:registration-certificate:upload:create']) ||
  checkRole([REGISTRATION_CERTIFICATE_MANAGER_ROLE])
)
const canRenewRegistrationCertificate = computed(() =>
  checkPermi(['dcc:registration-certificate:renewal:upload']) ||
  checkRole([REGISTRATION_CERTIFICATE_MANAGER_ROLE])
)
const canChangeRegistrationCertificate = computed(() =>
  checkPermi(['dcc:registration-certificate:change:submit']) ||
  checkRole([REGISTRATION_CERTIFICATE_MANAGER_ROLE])
)
const canRunRegistrationCertificateBusinessTimeSimulation = computed(() =>
  checkPermi(['dcc:registration-certificate:config:update'])
)
const businessTimeSimulationDate = ref('')
const businessTimeSimulationRunning = ref(false)
const businessTimeSimulationResult = ref('')

const CURRENT_SERVER_SORT_FIELDS = new Set<RegistrationCertificateSortField>([
  'certificateNo',
  'ownerCompanyName',
  'productName',
  'classification',
  'projectCode',
  'versionNo',
  'status',
  'hasProjectCode',
  'hasRegistrationFile',
  'approvalDate',
  'effectiveDate',
  'expiryDate',
  'reminder',
  'remark'
])

const OLD_SERVER_SORT_FIELDS = new Set<RegistrationCertificateSortField>([
  'certificateNo',
  'ownerCompanyName',
  'productName',
  'classification',
  'versionNo',
  'status',
  'expiryDate'
])

const currentColumnDefinitions: UserTableColumnDefinition[] = [
  { key: 'certificateType', label: '注册证类型', width: 120 },
  { key: 'certificateNo', label: '注册证编号', minWidth: 180, sortable: 'custom' },
  { key: 'productName', label: '产品', minWidth: 180, sortable: 'custom' },
  { key: 'ownerCompanyName', label: '所属公司', minWidth: 180, sortable: 'custom' },
  { key: 'status', label: '状态', width: 130, sortable: 'custom' },
  { key: 'expiryDate', label: '有效期至', width: 120, sortable: 'custom' },
  { key: 'reminder', label: '提醒状态', width: 120, sortable: 'custom' },
  { key: 'classification', label: '分类', minWidth: 110, sortable: 'custom' },
  { key: 'projectCode', label: '实际项目代码', minWidth: 150, sortable: 'custom' },
  { key: 'hasProjectCode', label: '项目代码', width: 110, sortable: 'custom' },
  { key: 'versionNo', label: '版本', width: 90, sortable: 'custom' },
  { key: 'approvalDate', label: '批准日', width: 120, sortable: 'custom' },
  { key: 'effectiveDate', label: '生效日', width: 120, sortable: 'custom' },
  { key: 'hasRegistrationFile', label: '注册证文件', width: 120, sortable: 'custom' },
  { key: 'remark', label: '备注', minWidth: 220, sortable: 'custom' },
  { key: 'actions', label: '操作', width: 270, hideable: false, business: false, sortable: false }
]

const oldColumnDefinitions: UserTableColumnDefinition[] = [
  { key: 'certificateNo', label: '注册证编号', minWidth: 180, sortable: 'custom' },
  { key: 'ownerCompanyName', label: '所属公司', minWidth: 180, sortable: 'custom' },
  { key: 'productName', label: '产品', minWidth: 180, sortable: 'custom' },
  { key: 'classification', label: '分类', minWidth: 110, sortable: 'custom' },
  { key: 'versionNo', label: '版本', width: 90, sortable: 'custom' },
  { key: 'status', label: '状态', width: 130, sortable: 'custom' },
  { key: 'expiryDate', label: '原有效期至', width: 140, sortable: 'custom' },
  { key: 'actions', label: '操作', width: 140, hideable: false, business: false, sortable: false }
]

const {
  columns: currentColumns,
  saving: currentColumnSaving,
  isColumnVisible: isCurrentColumnVisible,
  getColumnWidthString: getCurrentColumnWidthString,
  getColumnMinWidthString: getCurrentColumnMinWidthString,
  handleHeaderDragend: handleCurrentHeaderDragend,
  saveConfig: saveCurrentColumnConfig
} = useUserTableColumns(CURRENT_TABLE_KEY, currentColumnDefinitions)

const {
  columns: oldColumns,
  saving: oldColumnSaving,
  isColumnVisible: isOldColumnVisible,
  getColumnWidthString: getOldColumnWidthString,
  getColumnMinWidthString: getOldColumnMinWidthString,
  handleHeaderDragend: handleOldHeaderDragend,
  saveConfig: saveOldColumnConfig
} = useUserTableColumns(OLD_TABLE_KEY, oldColumnDefinitions)

const currentQuickFilterDefinitions = computed<TableQuickFilterDefinition[]>(() => [
  {
    key: 'certificateNo',
    label: '注册证编号',
    type: 'text',
    queryParamKey: 'certificateNo',
    placeholder: '输入注册证编号'
  },
  {
    key: 'ownerCompanyName',
    label: '所属公司',
    type: 'text',
    queryParamKey: 'ownerCompanyName',
    placeholder: '输入所属公司'
  },
  {
    key: 'productName',
    label: '产品名称',
    type: 'text',
    queryParamKey: 'productName',
    placeholder: '输入产品名称'
  },
  {
    key: 'classification',
    label: '分类',
    type: 'text',
    queryParamKey: 'classification',
    placeholder: '输入分类'
  },
  {
    key: 'registrantName',
    label: '注册人',
    type: 'text',
    queryParamKey: 'registrantName',
    placeholder: '输入注册人'
  },
  {
    key: 'modelSpecification',
    label: '型号规格',
    type: 'text',
    queryParamKey: 'modelSpecification',
    placeholder: '输入型号规格'
  },
  {
    key: 'productionAddress',
    label: '生产地址',
    type: 'text',
    queryParamKey: 'productionAddress',
    placeholder: '输入生产地址'
  },
  {
    key: 'entrustedEnterpriseName',
    label: '受托企业',
    type: 'text',
    queryParamKey: 'entrustedEnterpriseName',
    placeholder: '输入受托企业'
  },
  {
    key: 'projectCode',
    label: '实际项目代码',
    type: 'text',
    queryParamKey: 'projectCode',
    placeholder: '输入实际项目代码'
  },
  {
    key: 'status',
    label: '状态',
    type: 'select',
    queryParamKey: 'status',
    options: REGISTRATION_CERTIFICATE_STATUS_OPTIONS
  },
  {
    key: 'reminderState',
    label: '提醒状态',
    type: 'select',
    queryParamKey: 'reminderState',
    options: REGISTRATION_CERTIFICATE_REMINDER_FILTER_OPTIONS
  },
  {
    key: 'missingProjectCode',
    label: '项目代码',
    type: 'select',
    queryParamKey: 'missingProjectCode',
    options: [
      { label: '已提供', value: false },
      { label: '缺失', value: true }
    ]
  },
  {
    key: 'missingFile',
    label: '注册证文件',
    type: 'select',
    queryParamKey: 'missingFile',
    options: [
      { label: '已提供', value: false },
      { label: '缺失', value: true }
    ]
  },
  {
    key: 'firstObtainedStart', label: '首次获证起始', type: 'date', queryParamKey: 'firstObtainedStart', operators: ['gte']
  },
  {
    key: 'firstObtainedEnd', label: '首次获证截止', type: 'date', queryParamKey: 'firstObtainedEnd', operators: ['lte']
  },
  {
    key: 'approvalStart', label: '批准日期起始', type: 'date', queryParamKey: 'approvalStart', operators: ['gte']
  },
  {
    key: 'approvalEnd', label: '批准日期截止', type: 'date', queryParamKey: 'approvalEnd', operators: ['lte']
  },
  {
    key: 'effectiveStart', label: '生效日期起始', type: 'date', queryParamKey: 'effectiveStart', operators: ['gte']
  },
  {
    key: 'effectiveEnd', label: '生效日期截止', type: 'date', queryParamKey: 'effectiveEnd', operators: ['lte']
  },
  {
    key: 'expiryStart', label: '有效期起始', type: 'date', queryParamKey: 'expiryStart', operators: ['gte']
  },
  {
    key: 'expiryEnd', label: '有效期截止', type: 'date', queryParamKey: 'expiryEnd', operators: ['lte']
  }
])

const oldQuickFilterDefinitions = computed<TableQuickFilterDefinition[]>(() => [
  {
    key: 'certificateNo',
    label: '注册证编号',
    type: 'text',
    queryParamKey: 'certificateNo',
    placeholder: '输入注册证编号'
  },
  {
    key: 'ownerCompanyName',
    label: '所属公司',
    type: 'text',
    queryParamKey: 'ownerCompanyName',
    placeholder: '输入所属公司'
  },
  {
    key: 'productName',
    label: '产品名称',
    type: 'text',
    queryParamKey: 'productName',
    placeholder: '输入产品名称'
  },
  {
    key: 'classification',
    label: '分类',
    type: 'text',
    queryParamKey: 'classification',
    placeholder: '输入分类'
  },
  {
    key: 'registrantName',
    label: '注册人',
    type: 'text',
    queryParamKey: 'registrantName',
    placeholder: '输入注册人'
  },
  {
    key: 'modelSpecification',
    label: '型号规格',
    type: 'text',
    queryParamKey: 'modelSpecification',
    placeholder: '输入型号规格'
  },
  {
    key: 'productionAddress',
    label: '生产地址',
    type: 'text',
    queryParamKey: 'productionAddress',
    placeholder: '输入生产地址'
  },
  {
    key: 'entrustedEnterpriseName',
    label: '受托企业',
    type: 'text',
    queryParamKey: 'entrustedEnterpriseName',
    placeholder: '输入受托企业'
  },
  {
    key: 'projectCode',
    label: '实际项目代码',
    type: 'text',
    queryParamKey: 'projectCode',
    placeholder: '输入实际项目代码'
  },
  {
    key: 'firstObtainedStart', label: '首次获证起始', type: 'date', queryParamKey: 'firstObtainedStart', operators: ['gte']
  },
  {
    key: 'firstObtainedEnd', label: '首次获证截止', type: 'date', queryParamKey: 'firstObtainedEnd', operators: ['lte']
  },
  {
    key: 'approvalStart', label: '批准日期起始', type: 'date', queryParamKey: 'approvalStart', operators: ['gte']
  },
  {
    key: 'approvalEnd', label: '批准日期截止', type: 'date', queryParamKey: 'approvalEnd', operators: ['lte']
  },
  {
    key: 'effectiveStart', label: '生效日期起始', type: 'date', queryParamKey: 'effectiveStart', operators: ['gte']
  },
  {
    key: 'effectiveEnd', label: '生效日期截止', type: 'date', queryParamKey: 'effectiveEnd', operators: ['lte']
  },
  {
    key: 'expiryStart', label: '有效期起始', type: 'date', queryParamKey: 'expiryStart', operators: ['gte']
  },
  {
    key: 'expiryEnd', label: '有效期截止', type: 'date', queryParamKey: 'expiryEnd', operators: ['lte']
  }
])

const resolveRouteQueryText = (value: unknown) => {
  const rawValue = Array.isArray(value) ? value[0] : value
  if (rawValue === undefined || rawValue === null) {
    return undefined
  }
  const text = String(rawValue).trim()
  return /^[1-9]\d*$/.test(text) ? text : undefined
}

const syncRegistrationCertificateQueryFromRoute = () => {
  queryParams.productMasterId = resolveRouteQueryText(route.query.productMasterId)
  queryParams.projectCodeId = resolveRouteQueryText(route.query.projectCodeId)
  oldQueryParams.productMasterId = resolveRouteQueryText(route.query.productMasterId)
  oldQueryParams.projectCodeId = resolveRouteQueryText(route.query.projectCodeId)
  if (queryParams.productMasterId || queryParams.projectCodeId) {
    queryParams.pageNo = 1
    oldQueryParams.pageNo = 1
  }
}

const loadPage = async () => runCurrentQuery(cloneExportQuery(queryParams))
const submitCurrentFilters = () => {
  currentTableRef.value?.clearSelection()
  selectedCertificates.value = []
  return loadPage()
}
const loadCurrentPagination = async () => runCurrentQuery({ ...cloneExportQuery(appliedExportQuery.value), pageNo: queryParams.pageNo, pageSize: queryParams.pageSize })
const runCurrentQuery = async (query: DccRegistrationCertificatePageReqVO) => {
  const filterKey = exportQueryKey(query)
  if (filterKey !== submittedFilterKey) {
    currentTableRef.value?.clearSelection()
    selectedCertificates.value = []
    submittedFilterKey = filterKey
  }
  currentQuerySucceeded.value = false
  currentQueryError.value = getRegistrationCertificateQueryError(query)
  if (currentQueryError.value) {
    currentRequest.invalidate()
    message.error(currentQueryError.value)
    return false
  }
  try {
    return await currentRequest.run(() => getRegistrationCertificatePage(query), (page) => {
      list.value = page.list
      total.value = page.total
      appliedExportQuery.value = cloneExportQuery(query)
      currentQuerySucceeded.value = true
    })
  } catch (error) {
    if (!currentQuerySucceeded.value && !loading.value) currentQueryError.value = '查询失败，请重新查询'
    throw error
  }
}

const handleDeleteCertificate = async (row?: (typeof list.value)[number]) => {
  if (!canDeleteRegistrationCertificate.value) return
  const rows = row ? [row] : [...selectedCurrentPage.value]
  if (rows.length === 0 || deletingCertificate.value) return
  deletingCertificate.value = true
  try {
    try {
      const target = rows.length === 1
        ? `注册证（ID：${rows[0].certificateId}，产品：${rows[0].productName}，编号：${rows[0].certificateNo == null || rows[0].certificateNo === '' ? '未填写' : rows[0].certificateNo}）`
        : `选中的 ${rows.length} 条注册证`
      await message.delConfirm(`确认删除${target}吗？删除后从列表移除，历史版本、附件和审计证据仍保留。多选时逐条处理，失败项仍保留在列表中。`)
    } catch (error) {
      if (error === 'cancel' || error === 'close') return
      throw error
    }
    const results = await Promise.allSettled(rows.map((row) =>
      deleteRegistrationCertificate(row.certificateId, row.rowVersion, createSecureUuid())
    ))
    const failures = results.flatMap((result, index) => result.status === 'rejected'
      ? [{ certificateNo: rows[index].certificateNo, reason: result.reason }]
      : [])
    const deletedCount = rows.length - failures.length
    if (failures.length > 0) {
      message.error(`已删除 ${deletedCount} 条，${failures.length} 条删除失败：${failures.map((item) => item.certificateNo).join('、')}。历史证据已保留。`)
    }
    if (deletedCount > 0) {
      currentTableRef.value?.clearSelection()
      selectedCertificates.value = []
      if (list.value.length === deletedCount && queryParams.pageNo > 1) queryParams.pageNo -= 1
      await loadPage()
      await loadOldIndexPage()
    }
    if (failures.length > 0) {
      throw new AggregateError(failures.map((item) => item.reason), '部分注册证删除失败')
    }
    message.success(`已删除 ${deletedCount} 条注册证，历史证据已保留`)
  } finally {
    deletingCertificate.value = false
  }
}

const loadOldIndexPage = async () => {
  oldQueryError.value = getRegistrationCertificateQueryError(oldQueryParams)
  if (oldQueryError.value) {
    oldRequest.invalidate()
    message.error(oldQueryError.value)
    return false
  }
  return await oldRequest.run(() => getRegistrationCertificateOldIndexPage({ ...oldQueryParams }), (page) => {
    oldList.value = page.list
    oldTotal.value = page.total
  })
}

const applyRegistrationCertificateSort = (
  payload: RegistrationCertificateSortChange,
  query: RegistrationCertificatePageQuery,
  updateSortState: (state: RegistrationCertificateSortState) => void,
  allowedFields: Set<RegistrationCertificateSortField>,
  load: () => Promise<boolean>
) => {
  const sortField = payload.prop || payload.key
  const order = payload.order
  if (!order) {
    delete query.sortField
    delete query.sortOrder
    query.pageNo = 1
    updateSortState({})
    void load()
    return
  }
  if (!sortField || !allowedFields.has(sortField as RegistrationCertificateSortField)) {
    throw new Error(`注册证列表排序字段未配置：${sortField || '-'}`)
  }
  query.sortField = sortField as RegistrationCertificateSortField
  query.sortOrder = order === 'ascending' ? 'asc' : 'desc'
  query.pageNo = 1
  updateSortState({ key: sortField, prop: sortField, order })
  void load()
}

const handleCurrentSortChange = (payload: RegistrationCertificateSortChange) => {
  applyRegistrationCertificateSort(
    payload,
    queryParams,
    (state) => {
      currentSortState.value = state
    },
    CURRENT_SERVER_SORT_FIELDS,
    () => runCurrentQuery({ ...cloneExportQuery(appliedExportQuery.value), pageNo: 1, pageSize: queryParams.pageSize, sortField: queryParams.sortField, sortOrder: queryParams.sortOrder })
  )
}

const handleOldSortChange = (payload: RegistrationCertificateSortChange) => {
  applyRegistrationCertificateSort(
    payload,
    oldQueryParams,
    (state) => {
      oldSortState.value = state
    },
    OLD_SERVER_SORT_FIELDS,
    loadOldIndexPage
  )
}

const resetCurrentQuery = () => {
  for (const key of Object.keys(queryParams)) {
    if (key !== 'pageSize') delete (queryParams as Record<string, unknown>)[key]
  }
  queryParams.pageNo = 1
  currentSortState.value = {}
}

const currentQuickFilter = useTableQuickFilter(
  'dcc.registrationCertificate.current',
  currentQuickFilterDefinitions,
  queryParams,
  loadPage
)

const oldQuickFilter = useTableQuickFilter(
  'dcc.registrationCertificate.old',
  oldQuickFilterDefinitions,
  oldQueryParams,
  loadOldIndexPage
)

const handleTabChange = (tabName: string | number) => {
  if(tabName==='applications'){activeTab.value='applications';return}
  activeTab.value = tabName === 'old' ? 'old' : (tabName === 'test' ? 'test' : 'current')
  if (activeTab.value === 'old') {
    void loadOldIndexPage()
    return
  }
  if (activeTab.value === 'test') {
    return
  }
  void loadPage()
}

const openDetail = (certificateId: number | string, versionId: number | string) => {
  router.push({ path: `/mdm/registration-certificate/detail/${certificateId}`, query: { versionId: String(versionId) } })
}

const openChange = (row: DccRegistrationCertificatePageItemVO) => {
  selectedChangeCertificate.value = row
  showChangeDialog.value = true
}

const oldAccessSubmissionKeys = new Map<string, string>()
const requestingOldAccessId = ref('')
const requestOldAccess = async (certificateId: number | string) => {
  if (requestingOldAccessId.value) return
  requestingOldAccessId.value = String(certificateId)
  try {
    let purpose: string
    try {
      const result = await ElMessageBox.prompt('请填写查看旧证的用途', '申请查看旧证', {
        inputValidator: (value) => !!value?.trim() || '请填写用途'
      })
      purpose = result.value.trim()
    } catch (error) {
      if (error === 'cancel' || error === 'close') { oldAccessSubmissionKeys.delete(String(certificateId)); return }
      throw error
    }
    const key = oldAccessSubmissionKeys.get(String(certificateId)) ?? `DCC-REG-CERT-ACCESS-SUBMIT-${createSecureUuid()}`
    oldAccessSubmissionKeys.set(String(certificateId), key)
    await submitRegistrationCertificateAccessRequest({ certificateId, requestType: 'VIEW_OLD_CERTIFICATE', purpose }, key)
    oldAccessSubmissionKeys.delete(String(certificateId))
    message.success('申请已提交，审批通过后可查看')
  } finally {
    requestingOldAccessId.value = ''
  }
}

const openOldDetail = (certificateId: number | string, versionId: number | string) => {
  router.push({
    path: '/mdm/registration-certificate/detail/' + String(certificateId),
    query: { mode: 'old-detail', versionId: String(versionId) }
  })
}

const openUploadDialog = () => {
  showUploadDialog.value = true
}

const openReminderConfig = () => {
  reminderConfigDialogRef.value?.open()
}

const openRenewalDialog = (row: DccRegistrationCertificatePageItemVO) => {
  if (row.hasPendingRenewal) {
    ElMessage.warning('该注册证已有待审批或待生效的延续，请勿重复提交')
    return
  }
  selectedRenewalCertificate.value = row
  showRenewalDialog.value = true
}

const runBusinessTimeSimulation = async () => {
  if (!businessTimeSimulationDate.value) {
    ElMessage.warning('请选择模拟日期')
    return
  }
  try {
    await ElMessageBox.confirm(
      `将按 ${businessTimeSimulationDate.value} 处理当前租户所有符合条件的注册证，可能创建办理任务、启用新版本并发送通知。此操作会改变共享数据，是否继续？`,
      '确认触发每日任务',
      { type: 'warning', confirmButtonText: '确认执行', cancelButtonText: '取消' }
    )
  } catch (action) {
    if (action === 'cancel' || action === 'close') return
    throw action
  }
  businessTimeSimulationRunning.value = true
  businessTimeSimulationResult.value = ''
  try {
    const result = await simulateRegistrationCertificateBusinessTimeDailyRun({
      businessDate: businessTimeSimulationDate.value
    })
    businessTimeSimulationResult.value = `业务日期：${result.businessDate}；执行结果：${result.jobResult}`
    ElMessage.success('注册证业务时间模拟完成')
  } catch (error) {
    businessTimeSimulationResult.value = `执行失败：${error instanceof Error ? error.message : String(error)}`
    throw error
  } finally {
    businessTimeSimulationRunning.value = false
  }
}

const handleUploadSaved = async () => {
  showUploadDialog.value = false
  await router.push('/approval-center/todo?viewType=TODO')
}

const handleRenewalSaved = async () => {
  showRenewalDialog.value = false
  await loadPage()
}

const handleChangeSaved = async () => {
  showChangeDialog.value = false
  await loadPage()
}

onMounted(() => {
  syncRegistrationCertificateQueryFromRoute()
  void loadPage()
})

let registrationCertificateInitialActivationHandled = false

onActivated(async () => {
  if (!isRegistrationCertificateRoute()) {
    return
  }
  if (!registrationCertificateInitialActivationHandled) {
    registrationCertificateInitialActivationHandled = true
    return
  }
  syncRegistrationCertificateQueryFromRoute()
  if (activeTab.value === 'old') {
    await loadOldIndexPage()
    return
  }
  if (activeTab.value === 'test') {
    return
  }
  await loadPage()
})

watch(
  () => [route.path, route.query.productMasterId, route.query.projectCodeId],
  async () => {
    if (!isRegistrationCertificateRoute()) {
      return
    }
    syncRegistrationCertificateQueryFromRoute()
    if (activeTab.value === 'old') {
      await loadOldIndexPage()
      return
    }
    if (activeTab.value === 'test') {
      return
    }
    await loadPage()
  }
)


const listColumnFilterDefinitions0 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'status',
    label: '状态',
    type: 'text',
    getValue: (row) => [formatRegistrationCertificateStatus(row.status, row.visualState, row.expiryDate)].join(' ')
  },
  {
    key: 'reminder',
    label: '提醒状态',
    type: 'text',
    getValue: (row) => [formatRegistrationCertificateReminder(row.visualState, row.expiryDate)].join(' ')
  },
  {
    key: 'hasProjectCode',
    label: '项目代码',
    type: 'text',
    getValue: (row) => [formatMissingMarker(row.hasProjectCode)].join(' ')
  },
  {
    key: 'hasRegistrationFile',
    label: '注册证文件',
    type: 'text',
    getValue: (row) => [formatMissingMarker(row.hasRegistrationFile)].join(' ')
  }
])


const listColumnFilterDefinitions1 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'status',
    label: '状态',
    type: 'text',
    getValue: (row) =>
      [
        row.status === 'OLD'
          ? '已被替换，原有效期至 ' + formatRegistrationCertificateDate(row.expiryDate)
          : formatRegistrationCertificateStatus(row.status, row.visualState, row.expiryDate)
      ].join(' ')
  }
])
</script>

<style scoped>
.registration-certificate-current-table :deep(.certificate-reminder-light) {
  --el-table-tr-bg-color: var(--el-color-warning-light-9);
  --el-table-row-hover-bg-color: var(--el-color-warning-light-8);
}
.registration-certificate-current-table :deep(.el-table__body tr.certificate-expired > td.el-table__cell) {
  background: #f1f3f5 !important;
  color: #8a9199 !important;
}

.registration-certificate-current-table :deep(.certificate-reminder-bright) {
  --el-table-tr-bg-color: var(--el-color-danger-light-7);
  --el-table-row-hover-bg-color: var(--el-color-danger-light-5);
}

/* Keep reminder backgrounds visible on striped rows and fixed selection cells. */
.registration-certificate-current-table :deep(.el-table__body tr.certificate-reminder-light > td.el-table__cell),
.registration-certificate-current-table :deep(.el-table__body tr.certificate-reminder-bright > td.el-table__cell) {
  background-color: var(--el-table-tr-bg-color);
}

.registration-certificate-current-table :deep(.el-table__body tr.certificate-reminder-bright > td.el-table__cell) {
  color: var(--el-color-danger);
}

.registration-certificate-page {
  --el-color-primary: #008f86;
  --el-color-primary-light-3: #4db1aa;
  --el-color-primary-light-5: #80c7c2;
  --el-color-primary-light-7: #b3ddd9;
  --el-color-primary-light-8: #cce9e7;
  --el-color-primary-light-9: #e6f5f2;
  --el-color-primary-dark-2: #00726b;
  min-width: 0;
}

.registration-certificate-page :deep(.el-tabs__header) {
  margin-bottom: 8px;
}

.registration-certificate-page :deep(.unified-list-template__query-form) {
  gap: 8px;
  padding-bottom: 8px;
}

.registration-certificate-page :deep(.unified-list-template__toolbar) {
  flex-wrap: wrap;
  gap: 8px;
}

.registration-certificate-page :deep(.unified-list-template__toolbar .el-button) {
  margin-left: 0;
  min-height: 32px;
}

.registration-certificate-page :deep(.el-table) {
  --el-table-header-bg-color: #f5f8f9;
  --el-table-header-text-color: #52646e;
  --el-table-border-color: #dbe3e7;
  font-size: 13px;
}

.registration-certificate-page :deep(.el-table th.el-table__cell) {
  height: 40px;
  padding: 6px 0;
  font-size: 12px;
}

.registration-certificate-page :deep(.el-table td.el-table__cell) {
  padding: 8px 0;
}

.registration-certificate-page :deep(.el-pagination) {
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 8px;
  margin-bottom: 8px;
}

.registration-certificate-current-list {
  height: calc(100vh - var(--top-tool-height) - var(--tags-view-height) - 95px);
  min-height: 520px;
  overflow: hidden;
}

.registration-certificate-current-list :deep(.unified-list-template__query-form) {
  flex: 0 0 auto;
}

.registration-certificate-current-list :deep(.unified-list-template__table-shell) {
  display: flex;
  flex: 1 1 auto;
  min-height: 0;
  overflow: hidden;
}

.registration-certificate-current-list :deep(.el-pagination) {
  flex: 0 0 auto;
}

.registration-certificate-current-table-scroll-region {
  display: flex;
  flex: 1 1 auto;
  width: 100%;
  height: 100%;
  min-height: 0;
  overflow: hidden;
}

.registration-certificate-current-table {
  width: 100%;
}

/* 隐藏表头列宽拖动手柄的竖条，保留触摸拖动区域。 */
.registration-certificate-current-table :deep(.table-touch-column-resize::after) {
  display: none;
}

.registration-certificate-current-table :deep(.el-table__body-wrapper) {
  overflow-y: auto;
}

.registration-certificate-current-table :deep(.el-scrollbar__bar.is-horizontal) {
  display: block;
  height: 8px;
  opacity: 1;
}

.registration-certificate-current-table :deep(.el-scrollbar__bar.is-horizontal > div) {
  background-color: #9caec4;
}

@media (min-width: 1181px) {
  .registration-certificate-current-list.unified-list-template--single-line-toolbar
    :deep(.unified-list-template__query-form) {
    grid-template-columns: minmax(0, 1fr) auto;
  }

  .registration-certificate-current-list.unified-list-template--single-line-toolbar
    :deep(.unified-list-template__multi-filter) {
    min-width: 0;
  }

  .registration-certificate-current-list.unified-list-template--single-line-toolbar
    :deep(.table-multi-filter),
  .registration-certificate-current-list.unified-list-template--single-line-toolbar
    :deep(.table-multi-filter__tabs-empty) {
    min-width: 0;
  }

  .registration-certificate-current-list.unified-list-template--single-line-toolbar
    :deep(.unified-list-template__toolbar) {
    white-space: nowrap;
  }
}

.registration-certificate-row-actions {
  display: grid;
  width: 100%;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  align-items: center;
  justify-items: center;
  gap: 4px 8px;
}

.registration-certificate-row-actions--compact {
  grid-template-columns: none;
  grid-auto-flow: column;
  grid-auto-columns: minmax(0, 1fr);
  gap: 4px;
}

.registration-certificate-test-tab { padding: 8px 0; }
.registration-certificate-business-time-controls { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
.registration-certificate-business-time-result { margin-top: 8px; color: var(--el-color-success); }

.registration-certificate-row-actions--old-manager-view {
  grid-template-columns: minmax(0, 1fr);
  gap: 4px;
}

.registration-certificate-row-actions :deep(.el-button) {
  margin-left: 0;
  white-space: nowrap;
}

@media (max-width: 700px) {
  .registration-certificate-current-list {
    height: auto;
    min-height: 0;
    overflow: visible;
  }

  .registration-certificate-current-table-scroll-region {
    height: 480px;
    flex: none;
    min-width: 0;
  }

  .registration-certificate-page :deep(.unified-list-template__multi-filter) {
    width: 100%;
    min-width: 0;
  }

  .registration-certificate-page :deep(.table-multi-filter-field) {
    flex-wrap: wrap;
    min-width: 0;
    max-width: 100%;
  }

  .registration-certificate-page :deep(.table-multi-filter-field__value) {
    flex: 1 1 180px;
    width: auto;
    min-width: 0;
    max-width: 100%;
  }

  .registration-certificate-page :deep(.table-multi-filter-field__label) {
    white-space: normal;
    overflow-wrap: anywhere;
  }

  .registration-certificate-page :deep(.el-pagination__jump) {
    margin-left: 0;
  }

  .registration-certificate-page :deep(.unified-list-template__toolbar-actions),
  .registration-certificate-page :deep(.unified-list-template__toolbar) {
    width: 100%;
    min-width: 0;
    white-space: normal;
  }
}
</style>
