<template>
  <DefineConfig>
    <el-button v-hasPermi="['dcc:registration-certificate:config:query']" @click="configRouter.push({ name: 'DccRegistrationCertificateConfig' })">注册证配置</el-button>
    <el-button
      v-hasPermi="['dcc:registration-certificate:config:query']"
      @click="openReminderConfig"
    >
      <Icon icon="ep:bell" class="mr-5px" />通知设置
    </el-button>
  </DefineConfig>
  <DefineTools>
    <el-button
      v-if="canDeleteRegistrationCertificate"
      type="danger"
      :disabled="selectedCertificates.length === 0 || !currentQuerySucceeded || loading"
      :loading="selectingAll || deletingCertificate"
      @click="handleDeleteCertificate()"
    >
      <Icon icon="ep:delete" class="mr-5px" />删除
      <span v-if="selectedCertificates.length">（{{ deletionRows.length }}）</span>
    </el-button>
    <UserTableColumnSettings
      :columns="currentColumns" :saving="currentColumnSaving || columnLoading" reorderable
      :show-reset="false" @change="saveCurrentColumnConfig" />
  </DefineTools>
  <ContentWrap :body-style="{ padding: '8px 10px' }" :class="{ 'current-page': activeTab === 'current' }" class="registration-certificate-page" data-testid="registration-certificate-read-page">
    <el-tabs
      v-model="activeTab"
      data-testid="registration-certificate-tabs"
      @tab-change="handleTabChange"
    >
      <el-tab-pane name="current" label="注册证">
        <div class="registration-list" data-testid="registration-certificate-current-tab">
          <ListFilters
            ref="filtersRef" v-model:query="queryParams" :tree="canReadDirectory ? tree : undefined"
            :applied="appliedExportQuery" @search="submitCurrentFilters">
            <ListTools v-if="!compactTools" />
          </ListFilters>
          <RegistrationCertificateStatistics ref="statistics" />
          <el-alert v-if="currentColumnLoadError" :title="currentColumnLoadError" type="error" :closable="false">
            <el-button link type="primary" @click="loadColumns">重试</el-button>
          </el-alert>
          <el-alert v-if="currentQueryError" :title="currentQueryError" type="error" show-icon :closable="false">
            <el-button link type="primary" @click="retryQuery">重试</el-button>
          </el-alert>
          <div
            ref="workspace" class="catalog-workspace" :class="{ dragging, overlay: available < 762 }"
            @scroll.capture="scroll">
            <ProductDirectory
              v-if="canReadDirectory" v-show="!view.hidden" ref="panel"
              :style="{ width: width + 'px' }" :tree="tree" :selected-id="selectedId" :counts="counts"
              :ready="currentQuerySucceeded && !loading" v-model:opened="view.opened"
              @hide="toggle" @scroll="rememberTree" @select="selectDirectory" @changed="directoryChanged" />
            <div
              v-if="canReadDirectory && !view.hidden && available >= 762" class="splitter"
              role="separator" aria-label="调整目录宽度" tabindex="0" aria-orientation="vertical"
              aria-valuemin="270" :aria-valuemax="Math.min(620, available - 492)" :aria-valuenow="width"
              title="拖动调整目录宽度，双击恢复默认宽度"
              @pointerdown.prevent="startDrag" @pointermove="move" @lostpointercapture="endDrag"
              @dblclick="doubleClick" @keydown.left.prevent="resize(width - 10)" @keydown.right.prevent="resize(width + 10)">
            </div>
            <section class="catalog-results">
              <header class="catalog-summary">
                <el-button v-if="canReadDirectory" link :title="view.hidden ? '展开目录' : '收起目录'" @click="toggle">
                  <Icon :icon="view.hidden ? 'ep:expand' : 'ep:fold'" :size="18" />
                  <span v-if="view.hidden">产品目录</span>
                </el-button>
                <strong class="catalog-path" :title="currentPath">{{ currentPath }}</strong>
                <span v-if="currentQuerySucceeded" class="catalog-counts">
                  <template v-if="canReadDirectory"><b>{{ total }}</b> 条明细 · <b>{{ certificateTotal }}</b> 张证件</template>
                  <template v-else>共 {{ total }} 条记录</template>
                </span>
                <span v-if="filtersRef?.sortDescription" class="sort-description" :title="filtersRef.sortDescription">{{ filtersRef.sortDescription }}</span>
                <el-button class="density" link type="primary" @click="dense = !dense">{{ dense ? '标准行高' : '紧凑行高' }}</el-button>
              </header>
              <UnifiedListTemplate
                v-if="initialized"
                class="registration-certificate-current-list"
                :table-key="CURRENT_TABLE_KEY" :query-model="queryParams" :show-query-form="false"
                :columns="currentColumns" :total="total"
                :page="queryParams.pageNo" :limit="queryParams.pageSize" page-size-managed-by-parent
                @pagination="loadCurrentPagination"
                v-model:sort-state="currentSortState" @sort-change="handleCurrentSortChange"
              >
            <template #table="{ sortColumnAttrs, handleSortChange: handleTemplateSortChange }">
              <div class="registration-certificate-current-table-scroll-region">
                <el-table
                  ref="currentTableRef"
                  v-loading="loading || selectingAll || deletingCertificate"
                  :element-loading-text="selectingAll ? '正在勾选所有页的注册证' : ''"
                  class="registration-certificate-current-table"
                  data-user-table-column-explicit
                  :data-user-table-key="CURRENT_TABLE_KEY"
                  :data="list"
                  :row-class-name="({ row }) => row.expired ? 'certificate-expired' : row.reminderColor === 'BRIGHT' ? 'certificate-reminder-bright' : row.reminderColor === 'LIGHT' ? 'certificate-reminder-light' : ''"
                  height="100%"
                  border
                  :stripe="true"
                  :show-overflow-tooltip="true"
                  scrollbar-always-on
                  :row-key="rowKey"
                  :default-sort="initialTableSort"
                  :class="{ dense }"
                  @row-click="openRow"
                  @header-dragend="handleCurrentHeaderDragend"
                  @sort-change="handleTemplateSortChange"
                >
                <template #empty>
                  <div class="list-empty" v-if="!loading && !currentQueryError">
                    {{ hasCertificates ? '没有符合筛选条件的记录' : '暂无注册证信息' }}
                    <el-button v-if="hasCertificates" link type="primary" @click="filtersRef?.clear()">清除筛选</el-button>
                  </div>
                </template>
                <el-table-column width="40" fixed="left" align="center">
                  <template #header>
                    <el-checkbox
                      aria-label="全选当前查询结果（含所有页）"
                      title="全选当前查询结果（含所有页）"
                      :model-value="allCertificatesSelected"
                      :indeterminate="selectedCertificates.length > 0 && !allCertificatesSelected"
                      :disabled="!currentQuerySucceeded || !total || selectingAll || deletingCertificate"
                      @change="handleToggleAllCertificates"
                    />
                  </template>
                  <template #default="{ row }">
                    <el-checkbox
                      @click.stop
                      :aria-label="`选择注册证 ${row.certificateNo || row.certificateId}`"
                      :model-value="selectedVersionIds.has(String(row.versionId))"
                      :disabled="!currentQuerySucceeded || selectingAll || deletingCertificate"
                      @change="toggleCertificate(row, $event)"
                    />
                  </template>
                </el-table-column>
                <el-table-column
                  v-for="column in currentColumns.filter(item => item.visible && item.key !== 'actions')"
                  :key="column.key"
                  :prop="column.key"
                  :label="column.label"
                  :width="column.width"
                  :min-width="column.minWidth"
                  :show-overflow-tooltip="!['productName', 'displayNumber'].includes(column.key)"
                  v-bind="sortColumnAttrs(column)"
                >
                  <template #default="{ row }">
                    <el-tag
                      v-if="column.key === 'reminder' && !isFiling(parseFacts(row.factsJson)) && parseFacts(row.factsJson).certificateType !== 'FDA'"
                      :type="getRegistrationCertificateReminderTagType(row.reminderColor)"
                    >
                      {{ formatRegistrationCertificateReminder(row.visualState) }}
                    </el-tag>
                    <template v-else-if="column.key === 'productName'">
                      <div
                        v-for="name in productNames(row)" :key="name.language" :title="name.value"
                        :class="['product-line', name.language]">{{ name.value }}</div>
                      <span v-if="!productNames(row).length">—</span>
                    </template>
                    <div v-else-if="column.key === 'displayNumber' && cellValue(row, column.key)" class="number-cell">
                      <el-popover trigger="click" :width="380" placement="bottom-start">
                        <template #reference>
                          <button
                            class="number-text" aria-label="查看完整证书编号"
                            :title="cellValue(row, column.key)" @click.stop>{{ cellValue(row, column.key) }}</button>
                        </template>
                        <div class="whole-number" @click.stop>{{ cellValue(row, column.key) }}</div>
                      </el-popover>
                      <el-button
                        link type="primary" title="复制证书编号" aria-label="复制证书编号"
                        @click.stop="copyNumber(row)"><Icon icon="ep:copy-document" /></el-button>
                    </div>
                    <span v-else>{{ cellValue(row, column.key) || '—' }}</span>
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="isCurrentColumnVisible('actions')" label="操作" align="center"
                  fixed="right" :resizable="false" :width="getCurrentColumnWidthString('actions', 76)">
                  <template #default="{ row }">
                    <el-button
                      v-if="actionsFor(row).some(item => item.visible)"
                      link type="primary" :disabled="!currentQuerySucceeded || !actionsFor(row).some(item => !item.disabled)"
                      @click.stop="openModify(row)">修改</el-button>
                    <span v-else>—</span>
                  </template>
                </el-table-column>
                </el-table>
              </div>
            </template>
              </UnifiedListTemplate>
              <div v-else v-loading="loading" class="loading-area"></div>
            </section>
          </div>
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
            运行结果显示在下方；请在注册证列表及办理任务中核对业务变化。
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

      <el-tab-pane v-if="canReadOwnApplications" name="applications" label="我的上传申请"><MyApplications v-if="activeTab==='applications'"/></el-tab-pane>
    </el-tabs>
    <div v-show="activeTab === 'current'" class="management">
      <ConfigButtons v-if="!compactTools" />
      <el-popover v-if="compactTools || canBatchImportRegistrationWorkbook || canBatchExportRegistrationCertificates"
        trigger="click" width="auto" placement="bottom-end">
        <template #reference><el-button>更多操作</el-button></template>
        <div class="extra-actions">
          <ConfigButtons v-if="compactTools" />
          <ListTools v-if="compactTools" />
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
            :total="versionTotal"
            :directory-path="currentPath"
            :disabled-reason="exportDisabledReason"
          />
        </div>
      </el-popover>
      <el-button v-if="canUploadRegistrationCertificate" @click="showUploadDrafts = true">
        <Icon icon="ep:folder-opened" class="mr-5px" />我的草稿
      </el-button>
      <el-button v-if="canUploadRegistrationCertificate" type="primary" @click="openUploadDialog">
        <Icon icon="ep:upload" class="mr-5px" />上传注册证
      </el-button>
    </div>
  </ContentWrap>

  <MyUploadDrafts v-model="showUploadDrafts" @resume="resumeUploadDraft" />
  <RegistrationCertificateUploadDialog
    data-testid="registration-certificate-upload-dialog"
    v-model="showUploadDialog"
    :draft-id="uploadDraftId"
    @saved="handleUploadSaved"
  />
  <el-dialog
    v-model="showActions" title="注册证办理" width="min(740px, 94vw)" align-center
    destroy-on-close append-to-body class="registration-action-picker" @closed="selectedRow = undefined"
  >
    <template v-if="selectedRow">
      <div class="action-product">{{ cellValue(selectedRow, 'productName') }}</div>
      <div class="action-version">
        {{ cellValue(selectedRow, 'certificateType') }} · {{ cellValue(selectedRow, 'displayNumber') }} ·
        {{ selectedRow.status === 'PENDING_EFFECTIVE' ? '待生效证' : '现行证' }}
      </div>
      <div class="action-list" role="tablist" aria-label="选择办理业务">
        <button
          v-for="item in actionsFor(selectedRow)" :key="item.key" type="button" role="tab"
          :aria-label="item.label" :aria-disabled="item.disabled" :disabled="item.disabled"
          :class="['action-tab', { danger: item.key === 'void' }]" @click="enterAction(item.key)"
        >
          <strong>{{ item.label }}</strong>
          <span>{{ item.hint }}</span>
        </button>
      </div>
    </template>
  </el-dialog>
  <RegistrationCertificateReminderConfigDialog ref="reminderConfigDialogRef" />
</template>

<script setup lang="ts">
import { createReusableTemplate } from '@vueuse/core'
import UserTableColumnSettings from '@/components/UserTableColumnSettings/index.vue'
import ProductDirectory from './ProductDirectory.vue'
import { useCatalogLayout } from './useCatalogLayout'
import { buildDirectory } from './directoryModel'
import { getRegistrationCatalogPage, type CatalogDirectory, type CatalogPage } from '@/api/dcc/registrationCertificate/catalog'
import { useLatestListRequest } from '@/hooks/web/useServerListFilter'

import { isFiling, parseFacts } from '../shared/facts'
import ListFilters from './ListFilters.vue'
import RegistrationCertificateStatistics from './RegistrationCertificateStatistics.vue'
import { cellValue, classificationFilterOptions, labels, productNames, rowKey } from './listModel'
import { useCurrentListColumns } from './useCurrentListColumns'
import { handlingOptions, type Action } from '../handling/options'
import MyApplications from '../upload/MyApplications.vue'
import MyUploadDrafts from '../upload/MyUploadDrafts.vue'
const configRouter = useRouter()
import { computed, nextTick, onActivated, onDeactivated, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useRoute, useRouter } from 'vue-router'
import {
  deleteRegistrationCertificate,
  getRegistrationCertificatePage,
  simulateRegistrationCertificateBusinessTimeDailyRun,
  type DccRegistrationCertificatePageItemVO,
  type DccRegistrationCertificatePageReqVO,
  type RegistrationCertificateSortField
} from '@/api/dcc/registrationCertificate'
import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import {
  type TableQuickFilterDefinition
} from '@/hooks/web/useTableQuickFilter'
import WorkbookImport from '../historical-import/WorkbookImport.vue'
import ExcelExportButton from './ExcelExportButton.vue'
import { cloneExportQuery, exportQueryKey } from './exportScope'
import RegistrationCertificateUploadDialog from '../upload/UploadDialog.vue'
import { getRegistrationCertificateQueryError } from '../shared/queryValidation'
import RegistrationCertificateReminderConfigDialog from '../config/ReminderConfigDialog.vue'
import { checkPermi, checkRole } from '@/utils/permission'
import { useUserStore } from '@/store/modules/user'
import { createSecureUuid } from '@/utils/uuid'
import {
  REGISTRATION_CERTIFICATE_REMINDER_FILTER_OPTIONS,
  REGISTRATION_CERTIFICATE_STATUS_OPTIONS,
  formatRegistrationCertificateReminder,
  getRegistrationCertificateReminderTagType
} from '../shared/state'

defineOptions({ name: 'DccRegistrationCertificateIndex' })

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()
const REGISTRATION_CERTIFICATE_ROUTE_PATH = '/mdm/registration-certificate'
const REGISTRATION_CERTIFICATE_MANAGER_ROLE = 'dcc_registration_certificate_approver'
const canDeleteRegistrationCertificate = computed(() =>
  userStore.getRoles.some(role => role === 'super_admin' || role === 'tenant_admin')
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

const [DefineConfig, ConfigButtons] = createReusableTemplate()
const [DefineTools, ListTools] = createReusableTemplate()
const activeTab = ref<'current' | 'test' | 'applications'>('current')
const currentRequest = useLatestListRequest()
const currentQueryError = ref('')
const loading = currentRequest.loading
const list = ref<DccRegistrationCertificatePageItemVO[]>([])
type CertificateSelection = Pick<DccRegistrationCertificatePageItemVO,
  'certificateId' | 'versionId' | 'certificateNo' | 'productName' | 'rowVersion'>
const selectedCertificates = ref<CertificateSelection[]>([])
const selectingAll = ref(false)
const selectedVersionIds = computed(() => new Set(selectedCertificates.value.map(row => String(row.versionId))))
const currentTableRef = ref<{ clearSelection: () => void; sort: (prop: string, order: string) => void; clearSort: () => void }>()
let synchronizingCurrentSort = false
const currentQuerySucceeded = ref(false)
const appliedExportQuery = ref<DccRegistrationCertificatePageReqVO>({})
const canReadDirectory = computed(() =>
  checkPermi(['dcc:registration-certificate:query-current']) &&
  userStore.getRoles.some(role =>
    role === REGISTRATION_CERTIFICATE_MANAGER_ROLE || role === 'dcc_project_code_admin' ||
    role === 'tenant_admin' || role === 'super_admin'
  )
)
const layout = useCatalogLayout(appliedExportQuery)
const { workspace, panel, view, width, available, dragging, startDrag, move, endDrag, resize,
  doubleClick, toggle, scroll, rememberTree } = layout
const initialized = ref(false)
const dense = ref(false)
const directory = ref<CatalogDirectory>({ nodes: [], details: [] })
const tree = computed(() => buildDirectory(directory.value))
const counts = ref<Record<number, number>>({})
const certificateTotal = ref(0)
const versionTotal = ref(0)
const hasCertificates = ref(false)
const compactTools = computed(() => available.value < 940)
const selectedId = computed(() => appliedExportQuery.value.directoryId ?? 0)
const currentPath = computed(() => canReadDirectory.value ? tree.value.fullPath(selectedId.value) : '注册证')
const filtersRef = ref<InstanceType<typeof ListFilters>>()
// Element Plus applies default-sort after the header mounts, after the restored query has resolved.
const initialTableSort = computed(() => {
  const { sortField, sortOrder } = appliedExportQuery.value
  if (!sortField || !isCurrentColumnVisible(sortField)) return undefined
  return { prop: sortField, order: sortOrder === 'asc' ? 'ascending' as const : 'descending' as const }
})
let submittedFilterKey = ''
const exportDisabledReason = computed(() => loading.value ? '正在查询'
  : currentQueryError.value || !currentQuerySucceeded.value ? '查询失败，请重新查询'
  : total.value === 0 ? '暂无可导出数据' : '')
const deletingCertificate = ref(false)
const message = useMessage()
const total = ref(0)
const deletionRows = computed(() =>
  [...new Map(selectedCertificates.value.map(row => [String(row.certificateId), row])).values()])
const allCertificatesSelected = computed(() =>
  versionTotal.value > 0 && selectedVersionIds.value.size === versionTotal.value &&
  list.value.every(row => selectedVersionIds.value.has(String(row.versionId)))
)
const toggleCertificate = (row: CertificateSelection, checked: boolean | string | number) => {
  selectedCertificates.value = selectedCertificates.value.filter(item => String(item.versionId) !== String(row.versionId))
  if (checked) selectedCertificates.value.push(row)
}
const requestPage = async (query: DccRegistrationCertificatePageReqVO) => {
  if (canReadDirectory.value) return getRegistrationCatalogPage(query)
  return getRegistrationCertificatePage(query)
}
const toggleAllCertificates = async (checked: boolean | string | number) => {
  if (selectingAll.value || deletingCertificate.value || !currentQuerySucceeded.value) return
  selectedCertificates.value = []
  if (!checked) return
  const expected = total.value
  const generation = currentRequest.generation.value
  const query = cloneExportQuery(appliedExportQuery.value)
  const pageSize = 100
  const rows = new Map<string, CertificateSelection>()
  const details = new Set<string>()
  const changed = '注册证列表已变化，请重新查询后全选'
  selectingAll.value = true
  try {
    for (let pageNo = 1; pageNo <= Math.ceil(expected / pageSize); pageNo++) {
      const page = list.value.length === expected ? { list: list.value, total: expected }
        : await requestPage({ ...query, pageNo, pageSize })
      if (generation !== currentRequest.generation.value) return
      if (page.total !== expected || page.list.length !== Math.min(pageSize, expected - details.size))
        throw new Error(changed)
      for (const row of page.list) {
        if (details.has(rowKey(row))) throw new Error(changed)
        details.add(rowKey(row))
        rows.set(String(row.versionId), row)
      }
    }
    if (rows.size !== versionTotal.value || list.value.some(row =>
      rows.get(String(row.versionId))?.rowVersion !== row.rowVersion)) throw new Error(changed)
    selectedCertificates.value = [...rows.values()]
  } finally {
    selectingAll.value = false
  }
}
const handleToggleAllCertificates = (checked: boolean | string | number) =>
  toggleAllCertificates(checked).catch((error: unknown) => {
    message.error(error instanceof Error ? error.message : '全选注册证失败，请重新查询')
  })
const showUploadDialog = ref(false)
const showUploadDrafts = ref(false)
const uploadDraftId = ref<string>()
const showActions = ref(false)
const selectedRow = ref<DccRegistrationCertificatePageItemVO>()

const reminderConfigDialogRef = ref<InstanceType<typeof RegistrationCertificateReminderConfigDialog>>()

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

const queryParams = reactive<RegistrationCertificatePageQuery>({
  pageNo: 1, pageSize: 20, ...view.query, listFilters: undefined
})
if (canReadDirectory.value) queryParams.directoryId ??= 0
else {
  delete queryParams.directoryId
  delete queryParams.directoryAncestors
  if (queryParams.combinedFilters) delete queryParams.combinedFilters.catalogProductCode
  if (queryParams.sortField === 'catalogProductCode') {
    delete queryParams.sortField
    delete queryParams.sortOrder
  }
}
appliedExportQuery.value = cloneExportQuery(queryParams)
const currentSortState = ref<RegistrationCertificateSortState>({})
const canUploadRegistrationCertificate = computed(() =>
  checkPermi(['dcc:registration-certificate:upload:create']) ||
  checkRole(['dcc_registration_certificate_upload'])
)
const canReadOwnApplications = computed(() =>
  checkPermi(['dcc:registration-certificate:upload:create', 'dcc:registration-certificate:change:submit'])
)
const canRunRegistrationCertificateBusinessTimeSimulation = computed(() =>
  checkPermi(['dcc:registration-certificate:config:update'])
)
const businessTimeSimulationDate = ref('')
const businessTimeSimulationRunning = ref(false)
const businessTimeSimulationResult = ref('')

const CURRENT_SERVER_SORT_FIELDS = new Set<RegistrationCertificateSortField>(
  Object.keys(labels) as RegistrationCertificateSortField[]
)

const { columns: currentColumns, tableKey: CURRENT_TABLE_KEY, saving: currentColumnSaving,
 save: saveCurrentColumnConfig, drag: handleCurrentHeaderDragend,
 loadError: currentColumnLoadError, loading: columnLoading, load: loadColumns
} = useCurrentListColumns(appliedExportQuery, canReadDirectory.value)
const isCurrentColumnVisible = (key: string) => currentColumns.value.some(column=>column.key===key && column.visible)
const getCurrentColumnWidthString = (key: string, fallback?: number) => String(currentColumns.value.find(column=>column.key===key)?.width??fallback??'')

const currentQuickFilterDefinitions = computed<TableQuickFilterDefinition[]>(() => [
  {
    key: 'certificateNo',
    label: '注册证编号 / 备案编号',
    type: 'text',
    queryParamKey: 'certificateNo',
    placeholder: '输入注册证编号或备案编号'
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
    type: 'select',
    queryParamKey: 'classification',
    options: classificationFilterOptions(queryParams.certificateType),
    placeholder: '请选择分类'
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
    label: '版本状态',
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

const resolveRouteQueryText = (value: unknown) => {
  const rawValue = Array.isArray(value) ? value[0] : value
  if (rawValue === undefined || rawValue === null) {
    return undefined
  }
  const text = String(rawValue).trim()
  return /^[1-9]\d*$/.test(text) ? text : undefined
}

const syncRegistrationCertificateQueryFromRoute = () => {
  const productMasterId = resolveRouteQueryText(route.query.productMasterId)
  const projectCodeId = resolveRouteQueryText(route.query.projectCodeId)
  if (queryParams.productMasterId !== productMasterId || queryParams.projectCodeId !== projectCodeId) {
    queryParams.pageNo = 1
    queryParams.productMasterId = productMasterId
    queryParams.projectCodeId = projectCodeId
  }
}
const pageQuery = () => cloneExportQuery({
  ...appliedExportQuery.value, pageNo: queryParams.pageNo, pageSize: queryParams.pageSize,
  productMasterId: queryParams.productMasterId, projectCodeId: queryParams.projectCodeId
})
const statistics = ref<InstanceType<typeof RegistrationCertificateStatistics>>()
const loadPage = () => {
  void statistics.value?.load()
  return runCurrentQuery(pageQuery())
}
const loadCurrentPagination = (payload?: { page?: number; limit?: number }) => {
  if (payload?.page != null) queryParams.pageNo = payload.page
  if (payload?.limit != null) queryParams.pageSize = payload.limit
  return runCurrentQuery(pageQuery(), true)
}
const submitCurrentFilters = () => {
  void statistics.value?.load()
  const id = queryParams.directoryId
  if (id != null) queryParams.directoryAncestors = tree.value.ancestors(id)
  return runCurrentQuery(cloneExportQuery(queryParams), true, id !== selectedId.value ? id : undefined)
}
const selectDirectory = (directoryId: number) => {
  if (available.value < 762) view.hidden = true
  return runCurrentQuery({ ...pageQuery(), directoryId,
    directoryAncestors: tree.value.ancestors(directoryId), pageNo: 1 }, true)
}
const directoryChanged = (id: number) => runCurrentQuery(pageQuery(), false, id)
let lastAttempt: DccRegistrationCertificatePageReqVO
const retryQuery = () => runCurrentQuery(lastAttempt)
const runCurrentQuery = async (query: DccRegistrationCertificatePageReqVO, reset = false, reveal?: number) => {
  lastAttempt = query
  const filterKey = exportQueryKey(query)
  if (filterKey !== submittedFilterKey) {
    selectedCertificates.value = []
    submittedFilterKey = filterKey
  }
  currentQuerySucceeded.value = false
  currentQueryError.value = getRegistrationCertificateQueryError(query)
  if (currentQueryError.value) {
    currentRequest.invalidate()
    return false
  }
  layout.suspend()
  const current = currentRequest.generation.value + 1
  try {
    const success = await currentRequest.run(() => requestPage(query), (page) => {
      if ('directory' in page) {
        const result = page as CatalogPage
        directory.value = result.directory
        counts.value = result.counts
        certificateTotal.value = result.certificateTotal
        versionTotal.value = result.versionTotal
        hasCertificates.value = result.hasCertificates
        const id = result.directoryId
        const ancestors = tree.value.ancestors(id)
        const changed = id !== query.directoryId ||
          ancestors.join(',') !== (query.directoryAncestors ?? []).join(',')
        if (changed) {
          reveal = id
          selectedCertificates.value = []
        }
        view.opened = view.opened.filter(key => tree.value.nodes.has(key))
        if (!initialized.value && !layout.restored)
          view.opened = []
        query.directoryId = queryParams.directoryId = id
        query.directoryAncestors = queryParams.directoryAncestors = ancestors
        query.pageNo = result.pageNo
      } else {
        versionTotal.value = page.total
        hasCertificates.value = !!query.keyword || !!Object.keys(query.combinedFilters ?? {}).length
      }
      queryParams.pageNo = query.pageNo ?? 1
      list.value = page.list
      total.value = page.total
      appliedExportQuery.value = cloneExportQuery(query)
      currentQuerySucceeded.value = true
      initialized.value = true
    })
    if (!success) return false
    await nextTick()
    if (columnLoading.value) await new Promise<void>(resolve => {
      const stop = watch(columnLoading, value => { if (!value) { stop(); resolve() } })
    })
    if (current === currentRequest.generation.value && isRegistrationCertificateRoute())
      await layout.restore(reset, reveal)
    return true
  } catch (error) {
    if (current === currentRequest.generation.value) {
      currentQueryError.value = '查询失败，请重试。' + (error instanceof Error ? error.message : String(error))
      currentQuerySucceeded.value = false
      list.value = []
    }
    return false
  }
}

const handleDeleteCertificate = async (row?: (typeof list.value)[number]) => {
  if (!canDeleteRegistrationCertificate.value || !currentQuerySucceeded.value ||
      deletingCertificate.value || selectingAll.value) return
  const rows = row ? [row] : deletionRows.value
  if (rows.length === 0) return
  const generation = currentRequest.generation.value
  deletingCertificate.value = true
  try {
    try {
      const target = rows.length === 1
        ? `注册证（ID：${rows[0].certificateId}，产品：${rows[0].productName}，编号：${rows[0].certificateNo == null || rows[0].certificateNo === '' ? '未填写' : rows[0].certificateNo}）`
        : allCertificatesSelected.value
          ? `当前查询结果中的全部 ${rows.length} 条注册证（含所有页）`
          : `选中的 ${rows.length} 条注册证（含跨页勾选）`
      await message.delConfirm(`确认删除${target}吗？删除后从列表移除，历史版本、附件和审计证据仍保留。多选时逐条处理，失败项仍保留在列表中。`)
    } catch (error) {
      if (error === 'cancel' || error === 'close') return
      throw error
    }
    if (generation !== currentRequest.generation.value || !canDeleteRegistrationCertificate.value) {
      message.error('查询结果或权限已变化，请重新确认删除范围')
      return
    }
    const commands = rows.map(item => ({ item, key: createSecureUuid() }))
    const failures: { certificateNo: string; reason: unknown }[] = []
    const batchSize = 6
    for (let start = 0; start < commands.length; start += batchSize) {
      const batch = commands.slice(start, start + batchSize)
      const results = await Promise.allSettled(batch.map(({ item, key }) =>
        deleteRegistrationCertificate(item.certificateId, item.rowVersion, key)
      ))
      results.forEach((result, index) => {
        if (result.status !== 'rejected') return
        const item = batch[index].item
        failures.push({ certificateNo: item.certificateNo || String(item.certificateId), reason: result.reason })
      })
    }
    const deletedCount = rows.length - failures.length
    if (failures.length > 0) {
      message.error(`已删除 ${deletedCount} 条，${failures.length} 条删除失败：${failures.map((item) => item.certificateNo).join('、')}。历史证据已保留。`)
    }
    if (deletedCount > 0) {
      currentTableRef.value?.clearSelection()
      selectedCertificates.value = []
      if (generation === currentRequest.generation.value) {
        const lastPage = Math.max(1, Math.ceil((total.value - deletedCount) / queryParams.pageSize))
        queryParams.pageNo = Math.min(queryParams.pageNo, lastPage)
      }
      await loadPage()
    }
    if (failures.length > 0) {
      throw new AggregateError(failures.map((item) => item.reason), '部分注册证删除失败')
    }
    message.success(`已删除 ${deletedCount} 条注册证，历史证据已保留`)
  } finally {
    deletingCertificate.value = false
  }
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
  if (synchronizingCurrentSort) return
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

watch(
  () => {
    const { sortField, sortOrder } = appliedExportQuery.value
    return { sortField, sortOrder, visible: sortField && isCurrentColumnVisible(sortField) }
  },
  async ({ sortField, sortOrder, visible }) => {
    await nextTick()
    synchronizingCurrentSort = true
    try {
      const order = sortOrder === 'asc' ? 'ascending' : 'descending'
      currentSortState.value = sortField ? { key: sortField, prop: sortField, order } : {}
      // 显示字段变化只同步表头标记，保留已提交的服务端排序。
      if (sortField && visible) currentTableRef.value?.sort(sortField, order)
      else currentTableRef.value?.clearSort()
    } finally {
      synchronizingCurrentSort = false
    }
  }
)

const handleTabChange = (tabName: string | number) => {
  if (tabName === 'current') void loadPage()
  else layout.suspend()
}
const openRow = (row: DccRegistrationCertificatePageItemVO, column: any, event: MouseEvent) => {
  if (!currentQuerySucceeded.value || column?.label === '操作' ||
    (event.target as Element).closest('button,a,input,label,.el-dropdown,.el-checkbox,.el-table__cell:first-child')) return
  layout.persist()
  openDetail(row.certificateId, row.versionId)
}
const copyNumber = async (row: DccRegistrationCertificatePageItemVO) => {
  try {
    await navigator.clipboard.writeText(cellValue(row, 'displayNumber'))
    ElMessage.success('证书编号已复制')
  } catch (error) {
    ElMessage.error('复制失败，请展开编号后手动复制。' + String(error))
  }
}
const actionsFor = (row: DccRegistrationCertificatePageItemVO) => handlingOptions(row, userStore.getRoles)
const openModify = (row: DccRegistrationCertificatePageItemVO) => {
  if (!currentQuerySucceeded.value || !actionsFor(row).some(item => !item.disabled)) return
  selectedRow.value = row
  showActions.value = true
}
const enterAction = (action: Action) => {
  const row = selectedRow.value
  if (!row || !currentQuerySucceeded.value || !actionsFor(row).some(item => item.key === action && !item.disabled)) return
  showActions.value = false
  layout.persist()
  router.push({
    path: `/mdm/registration-certificate/handling/${row.certificateId}`,
    query: { versionId: String(row.versionId), catalogProductCode: row.catalogProductCode, action }
  })
}

const openDetail = (certificateId: number | string, versionId: number | string) => {
  router.push({ path: `/mdm/registration-certificate/detail/${certificateId}`, query: { versionId: String(versionId) } })
}

const resumeUploadDraft = (id: string) => {
  uploadDraftId.value = id
  showUploadDrafts.value = false
  showUploadDialog.value = true
}
const openUploadDialog = () => {
  uploadDraftId.value = undefined
  showUploadDialog.value = true
}

const openReminderConfig = () => {
  reminderConfigDialogRef.value?.open()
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

let active = false
onMounted(() => {
  syncRegistrationCertificateQueryFromRoute()
  active = true
  void loadPage()
})
onDeactivated(() => { active = false })
onActivated(() => {
  if (active || !isRegistrationCertificateRoute()) return
  active = true
  syncRegistrationCertificateQueryFromRoute()
  if (activeTab.value === 'current') void loadPage()
})
watch(
  () => [route.query.productMasterId, route.query.projectCodeId],
  () => {
    if (!active || !isRegistrationCertificateRoute()) return
    const last = [queryParams.productMasterId, queryParams.projectCodeId]
    syncRegistrationCertificateQueryFromRoute()
    if (last[0] !== queryParams.productMasterId || last[1] !== queryParams.projectCodeId) void loadPage()
  }
)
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
  margin-top: calc(8px - var(--app-content-padding));
  margin-bottom: 8px;
  --el-color-primary: #008f86;
  --el-color-primary-light-3: #4db1aa;
  --el-color-primary-light-5: #80c7c2;
  --el-color-primary-light-7: #b3ddd9;
  --el-color-primary-light-8: #cce9e7;
  --el-color-primary-light-9: #e6f5f2;
  --el-color-primary-dark-2: #00726b;
  min-width: 0;
}

.current-page :deep(> .el-card__body) {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: center;
  row-gap: 4px;
}
.current-page :deep(.el-card__body > .el-tabs) { display: contents; }
.current-page :deep(.el-card__body > .el-tabs > .el-tabs__header) { margin: 0; grid-area: 1 / 1; }
.current-page :deep(.el-card__body > .el-tabs > .el-tabs__content) { grid-area: 2 / 1 / 3 / -1; min-width: 0; }
.management, .extra-actions { display: flex; align-items: center; gap: 6px; }
.management { grid-area: 1 / 2; height: 40px; border-bottom: 2px solid var(--el-border-color-light); }
.extra-actions { flex-direction: column; align-items: stretch; }
.management :deep(.el-button), .extra-actions :deep(.el-button) { margin: 0; padding-inline: 9px; }
.sort-description { color: var(--el-text-color-secondary); font-size: 12px; white-space: nowrap; text-overflow: ellipsis; overflow: hidden; }
.registration-certificate-page :deep(.el-tabs__header) {
  margin-bottom: 6px;
}

.registration-list {
  display: flex;
  flex-direction: column;
  /* 16px outer spacing + 18px card padding and borders + 44px tab header and gap */
  height: calc(100dvh - var(--top-tool-height) - var(--tags-view-height) - 78px);
  min-height: 250px;
}
.catalog-workspace {
  display: flex;
  position: relative;
  min-height: 0;
  flex: 1;
  border: 1px solid var(--el-border-color);
  border-radius: 6px;
  overflow: hidden;
}
.catalog-workspace .directory { flex: none; background: var(--el-bg-color); }
.catalog-workspace.overlay .directory { position: absolute; inset: 0 auto 0 0; z-index: 12; box-shadow: var(--el-box-shadow); }
.catalog-workspace.dragging { user-select: none; cursor: col-resize; }
.splitter {
  display: grid;
  place-items: center;
  width: 12px;
  flex: none;
  touch-action: none;
  cursor: col-resize;
  background: linear-gradient(90deg, transparent 5px, var(--el-border-color) 5px 6px, transparent 6px);
}
.splitter::after { content: ''; border-radius: 4px; width: 5px; height: 42px; background: var(--el-border-color-darker); }
.splitter:hover::after, .splitter:focus-visible::after, .dragging .splitter::after { background: var(--el-color-primary); }
.catalog-results { display: flex; flex-direction: column; flex: 1; min-width: 0; container-type: inline-size; padding-inline: 7px 10px; }
.catalog-summary { display: flex; align-items: center; gap: 10px; height: 38px; flex: none; font-size: 13px; }
.catalog-path { overflow: hidden; white-space: nowrap; text-overflow: ellipsis; color: var(--el-text-color-primary); }
.catalog-counts { font-size: 12px; white-space: nowrap; color: var(--el-text-color-secondary); }
.catalog-counts b { color: var(--el-color-primary); font-size: 14px; }
.catalog-summary .density { margin-left: auto; font-size: 12px; }
.loading-area { flex: 1; }
.registration-certificate-current-list,
.registration-certificate-current-list :deep(.unified-list-template__table-shell),
.registration-certificate-current-table-scroll-region {
  display: flex;
  flex: 1 1 0;
  min-width: 0;
  min-height: 0;
  overflow: hidden;
}
.registration-certificate-current-list { flex-direction: column; height: auto; }
.registration-certificate-current-list :deep(.el-pagination) {
  flex: none;
  flex-wrap: wrap;
  gap: 4px;
  margin-block: 3px;
}
.registration-certificate-current-list :deep(.el-pagination > *) { margin: 0; }
@container (max-width: 610px) {
  .registration-certificate-current-list :deep(.el-pagination .el-select) { width: 100px; }
  .registration-certificate-current-list :deep(.el-pagination .el-pager li) { min-width: 26px; margin-inline: 1px; }
  .registration-certificate-current-list :deep(.el-pagination .el-pagination__editor) { width: 44px; }
}
.registration-certificate-current-table {
  --el-table-header-bg-color: var(--el-fill-color-light);
  --el-table-header-text-color: var(--el-text-color-regular);
  width: 100%;
  font-size: 13px;
}
.catalog-results .registration-certificate-current-table :deep(th.el-table__cell) { height: 38px; padding: 0; }
.registration-certificate-current-table :deep(th .cell) { white-space: nowrap; padding-inline: 6px; }
.registration-certificate-current-table :deep(.el-table__body-wrapper .el-scrollbar__view) { padding-bottom: 16px; }
.registration-certificate-current-table :deep(.el-table__row) { cursor: pointer; }
.registration-certificate-current-table :deep(td.el-table__cell) { padding: 3px 0; }
.registration-certificate-current-table :deep(.el-checkbox) { height: 30px; }
.registration-certificate-current-table.dense :deep(td.el-table__cell) { padding: 2px 0; }
.registration-certificate-current-table :deep(.table-touch-column-resize::after) { display: none; }
/* UnifiedListTemplate 默认隐藏滚动条，宽表需要保留底部的横向拖动入口。 */
.registration-certificate-current-table :deep(.el-scrollbar__bar.is-horizontal) {
  display: block;
  height: 12px;
  opacity: 1;
  --el-scrollbar-opacity: 0.65;
  --el-scrollbar-hover-opacity: 0.9;
}
.registration-certificate-current-table :deep(.el-scrollbar__bar.is-vertical) { width: 8px; }
.product-line { white-space: normal; overflow-wrap: anywhere; line-height: 19px; }
.number-text { overflow: hidden; white-space: nowrap; text-overflow: ellipsis; line-height: 20px; }
.product-line + .product-line { color: var(--el-text-color-secondary); font-size: 12px; }
.number-cell { display: flex; align-items: center; gap: 5px; }
.number-text {
  padding: 0;
  min-width: 0;
  color: inherit;
  background: transparent;
  border: 0;
  font: inherit;
  cursor: pointer;
  text-align: left;
}
.number-text:hover { color: var(--el-color-primary); text-decoration: underline; }
.whole-number { white-space: pre-wrap; overflow-wrap: anywhere; max-height: 45vh; overflow: auto; }
.list-empty { display: flex; justify-content: center; align-items: center; gap: 10px; }
.registration-certificate-test-tab { padding: 8px 0; }
.registration-certificate-business-time-controls { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
.registration-certificate-business-time-result { margin-top: 8px; color: var(--el-color-success); }
</style>
<style scoped>
.action-product { font-size: 17px; font-weight: 600; overflow-wrap: anywhere; white-space: pre-line; color: var(--el-text-color-primary); }
.action-version { margin-top: 6px; overflow-wrap: anywhere; color: var(--el-text-color-secondary); }
.action-list { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; margin: 22px 0 6px; }
.action-tab {
  padding: 18px 10px; border: 1px solid var(--el-border-color); border-radius: 8px; cursor: pointer;
  background: var(--el-bg-color); color: var(--el-color-primary);
}
.action-tab strong { font-size: 18px; }
.action-tab span { display: block; margin-top: 8px; font-size: 13px; line-height: 1.5; color: var(--el-text-color-regular); }
.action-tab.danger { color: var(--el-color-danger); }
.action-tab:disabled { background: var(--el-fill-color-light); color: var(--el-text-color-secondary); cursor: not-allowed; }
.action-tab:disabled span { color: var(--el-text-color-secondary); }
.action-tab:enabled:is(:hover, :focus-visible) { border-color: currentColor; background: var(--el-color-primary-light-9); }
.action-tab.danger:enabled:is(:hover, :focus-visible) { background: var(--el-color-danger-light-9); }
@media (max-width: 620px) { .action-list { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
</style>
