<template>
  <ContentWrap class="edhr-record-viewport">
    <UnifiedListTemplate
      table-key="mes.pro.edhr.deviation.main"
      single-line-toolbar
      :query-model="query"
      :filter-definitions="filterDefinitions"
      :show-quick-filter-label="false"
      :quick-filter-state="quickFilter.state"
      :operator-options="[]"
      :columns="listColumnState"
      :show-column-settings="false"
      :total="total"
      v-model:page="query.pageNo"
      v-model:limit="query.pageSize"
      @pagination="load"
      @update:quick-filter-state="quickFilter.updateState"
      @quick-filter-query="quickFilter.applyQuickFilter"
      @sort-change="handleSortChange"
      server-filter
      :server-filter-query="load"
      :column-filter-definitions="listColumnFilterDefinitions0"
    >
      <template #actions>
        <el-button v-hasPermi="['mes:pro-edhr-deviation:create']" type="primary" @click="openCreate">发起偏差</el-button>
        <el-button v-if="selectedCritical.length > 0" v-hasPermi="['mes:pro-edhr-nonconformance-review:deviation-create']" type="danger" @click="openBatchNcr">批量发起不合格审批（{{ selectedCritical.length }}）</el-button>
      </template>
      <template #table="{ resolveRows, sortColumnAttrs, handleSortChange: handleTemplateSortChange }">
        <el-table border :allow-drag-last-column="true" height="100%" v-loading="loading" :data="resolveRows(rows)" empty-text="没有偏差" row-key="id" @selection-change="handleSelectionChange" @sort-change="handleTemplateSortChange">
          <el-table-column type="selection" width="48" :selectable="isCriticalOpen" />
          <el-table-column prop="deviationCode" label="偏差编号" min-width="180" v-bind="sortColumnAttrs('deviationCode')" />
          <el-table-column prop="workOrderCode" label="生产订单号" min-width="180" ><template #default="{ row }"><WorkOrderCodeLink :code="row.workOrderCode" :work-order-id="row.workOrderId" /></template></el-table-column><el-table-column prop="batchExecutionCode" label="关联批记录" min-width="180"><template #default="{ row }"><BatchExecutionCodeLink :code="row.batchExecutionCode" :batch-execution-id="row.batchExecutionId" /></template></el-table-column>
          <el-table-column prop="batchCode" label="批号" min-width="140" />
          <el-table-column prop="level" label="等级" width="100" v-bind="sortColumnAttrs('level')"><template #default="{ row }"><el-tag :type="row.level === 'CRITICAL' ? 'danger' : 'warning'">{{ row.level === 'CRITICAL' ? '重大' : '普通' }}</el-tag></template></el-table-column>
          <el-table-column prop="status" label="状态" width="100" v-bind="sortColumnAttrs('status')"><template #default="{ row }"><span :style="{ color: row.status === 'OPEN' ? 'var(--el-color-danger)' : 'var(--el-color-success)' }">{{ row.status === 'OPEN' ? '未处理' : '已处理' }}</span></template></el-table-column>
          <el-table-column prop="transferToNcrBlockedReason" label="转审说明" min-width="240" show-overflow-tooltip />
          <el-table-column prop="initiatedAt" label="发起时间" min-width="180" v-bind="sortColumnAttrs('initiatedAt')"><template #default="{ row }">{{ formatTime(row.initiatedAt) }}</template></el-table-column>
          <el-table-column label="操作" width="100" fixed="right"><template #default="{ row }"><el-button link type="primary" @click="openDetail(row.id)">详情</el-button></template></el-table-column>
        </el-table>
      </template>
    </UnifiedListTemplate>
    <el-dialog v-model="detailVisible" title="偏差详情" width="min(1240px, calc(100vw - 32px))" top="5vh" class="edhr-detail-surface" destroy-on-close append-to-body>
      <DeviationDetail v-if="detailVisible && detailId" :id="detailId" :actions-target="detailActionsTarget" @closed="load" />
      <template #footer>
        <div class="flex flex-wrap items-center justify-between gap-12px">
          <div ref="detailActionsTarget"></div>
          <el-button size="default" @click="detailVisible = false">关闭</el-button>
        </div>
      </template>
    </el-dialog>
    <el-dialog v-model="createVisible" title="发起偏差" width="680px" destroy-on-close>
      <el-alert v-if="createError" :title="createError" type="error" :closable="false" show-icon class="mb-12px" />
      <el-form ref="createFormRef" :model="createForm" :rules="createRules" label-width="110px">
        <el-form-item label="生产订单号" prop="workOrderId"><el-select v-model="createForm.workOrderId" filterable remote clearable :remote-method="loadOrderOptions" :loading="orderLoading" placeholder="搜索并选择生产订单号" style="width: 100%"><el-option v-for="item in orderOptions" :key="item.workOrderId" :label="item.workOrderCode" :value="item.workOrderId"><span>{{ item.workOrderCode }}</span><span class="ml-12px text-gray-400">{{ item.batchCode }}</span></el-option></el-select></el-form-item>
        <el-form-item label="等级" prop="level"><el-radio-group v-model="createForm.level"><el-radio label="NORMAL">普通</el-radio><el-radio label="CRITICAL">重大</el-radio></el-radio-group></el-form-item>
        <el-form-item label="分类" prop="categoryCodes"><el-checkbox-group v-model="createForm.categoryCodes"><el-checkbox v-for="item in categoryOptions" :key="item.value" :label="item.value">{{ item.label }}</el-checkbox></el-checkbox-group></el-form-item>
        <el-form-item label="偏差描述" prop="description"><el-input v-model="createForm.description" type="textarea" :rows="3" maxlength="4000" show-word-limit /></el-form-item>
        <el-form-item label="等级依据" prop="levelBasis"><el-input v-model="createForm.levelBasis" type="textarea" :rows="2" maxlength="4000" show-word-limit /></el-form-item>
        <el-form-item label="发现位置"><el-input v-model="createForm.discoveryLocation" maxlength="255" /></el-form-item>
        <el-form-item label="紧急措施"><el-input v-model="createForm.emergencyAction" type="textarea" :rows="2" maxlength="4000" /></el-form-item>
        <el-form-item label-width="0" prop="signaturePassword"><SignatureCredentialInput :signature="createFields" v-if="createVisible" v-model="createForm.signaturePassword" role="group" aria-label="电子签名" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="createVisible = false">取消</el-button><el-button type="primary" :loading="createLoading" @click="submitCreate">签名并发起</el-button></template>
    </el-dialog>
    <el-dialog v-model="batchNcrVisible" title="批量发起不合格审批" width="520px" destroy-on-close>
      <el-alert type="info" :closable="false" :title="`将关联 ${selectedCritical.length} 条同一批记录的重大偏差`" class="mb-12px" />
      <el-form label-width="110px">
        <el-form-item label="不合格原因" required><el-input v-model="batchNcrForm.nonconformanceReason" type="textarea" :rows="4" maxlength="500" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="batchNcrForm.remark" type="textarea" :rows="2" maxlength="500" /></el-form-item>
        <el-form-item label="QA评审责任人" required><QaReviewerSelect v-model="batchNcrForm.qaReviewerUserId" placeholder="请选择具备QA处置权限的责任人" /></el-form-item>
        <el-form-item label-width="0" required><SignatureCredentialInput :signature="ncrFields" v-if="batchNcrVisible" v-model="batchNcrForm.signaturePassword" role="group" aria-label="电子签名" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="batchNcrVisible = false">取消</el-button><el-button type="danger" :loading="batchNcrLoading" @click="submitBatchNcr">签名并发起</el-button></template>
    </el-dialog>
  </ContentWrap>
</template>

<script setup lang="ts">
import SignatureCredentialInput from '@/components/SignatureCredentialInput/SignatureCredentialInput.vue'
import { createSignature } from '@/components/SignatureCredentialInput/signatureTime'
import { createSecureUuid } from '@/utils/uuid'
import BatchExecutionCodeLink from '@/components/BatchExecutionCodeLink.vue'
import WorkOrderCodeLink from '@/components/WorkOrderCodeLink.vue'
import { type ListColumnFilterDefinition } from '@/hooks/web/useListColumnFilter'

import '@/views/mes/pro/edhr-batch/record-viewport.css'
import { getStandaloneDeviationEligibility, createDeviation, getDeviationOrderOptions, getDeviationPage, type DeviationOrderOptionRespVO, type DeviationCreateReqVO, type DeviationRespVO } from '@/api/mes/pro/edhr/deviation'
import type { FormInstance, FormRules } from 'element-plus'
import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import { useTableQuickFilter, type TableQuickFilterDefinition } from '@/hooks/web/useTableQuickFilter'
import { useUserTableColumns, type UserTableColumnDefinition } from '@/hooks/web/useUserTableColumns'
import dayjs from 'dayjs'
import DeviationDetail from './DeviationDetail.vue'
import QaReviewerSelect from '@/views/mes/pro/edhr-nonconformance/QaReviewerSelect.vue'
import { createCriticalDeviationReview } from '@/api/mes/pro/edhr/nonconformanceReview'
import { useApprovalCenterInvalidationStore } from '@/store/modules/approvalCenterInvalidation'
import { createFormalActionGuard } from '@/store/modules/approvalCenterInvalidationState'
const createFields = createSignature()
const ncrFields = createSignature()

const message = useMessage()
const approvalInvalidation = useApprovalCenterInvalidationStore()
const route = useRoute()
const loading = ref(false)
const rows = ref<DeviationRespVO[]>([])
const selectedCritical = ref<DeviationRespVO[]>([])
const batchNcrVisible = ref(false)
const batchNcrLoading = ref(false)
const batchNcrForm = reactive({ nonconformanceReason: '', remark: '', signaturePassword: '', qaReviewerUserId: undefined as string | number | undefined })
const batchNcrGuard = createFormalActionGuard(() => JSON.stringify([
  approvalInvalidation.syncSession().key, route.fullPath,
  selectedCritical.value.map(row => [row.id, row.batchExecutionId, row.activeOrderId])
]))
const resetBatchNcrContext = () => { batchNcrGuard.invalidate(); batchNcrLoading.value = false; batchNcrForm.signaturePassword = '' }
watch(batchNcrVisible, resetBatchNcrContext, { flush: 'sync' })
watch(() => approvalInvalidation.syncSession().key, () => { resetBatchNcrContext(); batchNcrVisible.value = false }, { flush: 'sync' })
watch(() => route.fullPath, () => { resetBatchNcrContext(); batchNcrVisible.value = false }, { flush: 'sync' })
onDeactivated(resetBatchNcrContext)
onBeforeUnmount(resetBatchNcrContext)
const total = ref(0)
const detailVisible = ref(false)
const detailActionsTarget = ref<HTMLElement | null>(null)
const detailId = ref<number>()
const query = reactive({ listFilters: undefined as string | undefined, pageNo: 1, pageSize: 10, search: '', level: undefined as 'NORMAL' | 'CRITICAL' | undefined, initiatedAt: [] as string[], sortField: '', sortOrder: undefined as 'asc' | 'desc' | undefined })
const formatTime = (value?: string | number | null) => {
  if (value == null || value === '') return '--'
  const formatted = dayjs(value)
  return formatted.isValid() ? formatted.format('YYYY-MM-DD HH:mm:ss') : String(value)
}
const listColumns: UserTableColumnDefinition[] = [
  { key: 'deviationCode', label: '偏差编号', minWidth: 180 },
  { key: 'workOrderCode', label: '生产订单号', minWidth: 180 },
  { key: 'batchExecutionCode', label: '关联批记录', minWidth: 180 },
  { key: 'batchCode', label: '批号', minWidth: 140 },
  { key: 'level', label: '等级', width: 100 },
  { key: 'status', label: '状态', width: 100 },
  { key: 'initiatedAt', label: '发起时间', minWidth: 180 },
  { key: 'operation', label: '操作', width: 100, hideable: false, business: false }
]
const { columns: listColumnState } = useUserTableColumns('mes.pro.edhr.deviation.main', listColumns)
const filterDefinitions: TableQuickFilterDefinition[] = [
  { key: 'search', label: '关键词', type: 'text', queryParamKey: 'search', placeholder: '偏差编号、生产订单号、批号或批记录' },
  { key: 'level', label: '等级', type: 'select', queryParamKey: 'level', options: [{ label: '普通', value: 'NORMAL' }, { label: '重大', value: 'CRITICAL' }] },
  { key: 'initiatedAt', label: '发起时间', type: 'dateRange', queryParamKey: 'initiatedAt' }
]
let requestSerial = 0
const createVisible = ref(false)
const createLoading = ref(false)
const createError = ref('')
const createFormRef = ref<FormInstance>()
const orderLoading = ref(false)
const orderOptions = ref<DeviationOrderOptionRespVO[]>([])
const categoryOptions = [
  { label: '生产过程', value: 'PRODUCTION_PROCESS' }, { label: '生产公用系统', value: 'PRODUCTION_UTILITY' },
  { label: '检验', value: 'INSPECTION' }, { label: '验证确认', value: 'VALIDATION_CONFIRMATION' },
  { label: '物料管理', value: 'MATERIAL_MANAGEMENT' }, { label: '文件记录', value: 'DOCUMENT_RECORD' },
  { label: '产品放行', value: 'PRODUCT_RELEASE' }, { label: '其他系统', value: 'OTHER_SYSTEM' }
]
const createForm = reactive<DeviationCreateReqVO>({ workOrderId: undefined, level: 'NORMAL', categoryCodes: [], description: '', levelBasis: '', discoveryLocation: '', emergencyAction: '', idempotencyKey: '', signaturePassword: '' })
const createRules: FormRules = {
  workOrderId: [{ required: true, message: '请选择生产订单号', trigger: 'change' }],
  level: [{ required: true, message: '请选择偏差等级', trigger: 'change' }],
  categoryCodes: [{ type: 'array', min: 1, required: true, message: '至少选择一个分类', trigger: 'change' }],
  description: [{ required: true, message: '请填写偏差描述', trigger: 'blur' }],
  levelBasis: [{ required: true, message: '请填写等级依据', trigger: 'blur' }],
  signaturePassword: [{ required: true, message: '请输入所选签名方式的六位 PIN 码或密码', trigger: 'blur' }]
}

const load = async () => {
  const serial = ++requestSerial
  const sessionKey = approvalInvalidation.syncSession().key
  const routeKey = route.fullPath
  const isCurrent = () => serial === requestSerial && routeKey === route.fullPath && approvalInvalidation.isCurrent(sessionKey)
  loading.value = true
  try {
    const data = await getDeviationPage({ ...query, initiatedAtStart: query.initiatedAt?.[0], initiatedAtEnd: query.initiatedAt?.[1] }, { ignoreErrorMessage: true, isRequestContextCurrent: isCurrent })
    if (!isCurrent()) return false
    rows.value = data.list || []
    total.value = data.total || 0
    return true
  } catch (error: any) {
    if (!isCurrent()) return false
    rows.value = []
    const status = error?.response?.status
    message.error(status === 403 ? '当前账号没有偏差查询权限' : status === 401 ? '登录状态已失效，请重新登录' : '偏差查询失败，请重试')
    return false
  } finally { if (isCurrent()) loading.value = false }
}
const quickFilter = useTableQuickFilter('mes.pro.edhr.deviation.main', filterDefinitions, query, async () => { await load() })
const handleSortChange = (state: { key?: string; prop?: string; order?: 'ascending' | 'descending' | null }) => {
  query.sortField = state.key || state.prop || ''
  query.sortOrder = state.order === 'ascending' ? 'asc' : state.order === 'descending' ? 'desc' : undefined
  query.pageNo = 1
  void load()
}
const openDetail = (id: number) => { detailId.value = id; detailVisible.value = true }
const isCriticalOpen = (row: DeviationRespVO) => row.level === 'CRITICAL' && row.status === 'OPEN' && row.canTransferToNcr === true
const handleSelectionChange = (selection: DeviationRespVO[]) => {
  const eligible = selection.filter(isCriticalOpen)
  const batchIds = [...new Set(eligible.map(row => row.batchExecutionId != null ? `batch:${row.batchExecutionId}` : `order:${row.activeOrderId}`))]
  selectedCritical.value = batchIds.length <= 1 ? eligible : []
}
const openBatchNcr = () => {
  resetBatchNcrContext()
  if (!selectedCritical.value.length || !selectedCritical.value.every(isCriticalOpen)) return
  batchNcrForm.nonconformanceReason = ''
  batchNcrForm.qaReviewerUserId = undefined
  batchNcrForm.remark = ''
  batchNcrForm.signaturePassword = ''
  batchNcrVisible.value = true
}
const submitBatchNcr = async () => {
  if (batchNcrLoading.value) return
  const reason = batchNcrForm.nonconformanceReason.trim()
  const password = batchNcrForm.signaturePassword.trim()
  if (!batchNcrForm.qaReviewerUserId) { message.error('请选择QA评审责任人'); return }
  if (!reason || !password || !selectedCritical.value.length || !selectedCritical.value.every(isCriticalOpen)) return
  const batchExecutionId = selectedCritical.value[0].batchExecutionId
  const activeOrderId = batchExecutionId == null ? selectedCritical.value[0].activeOrderId : undefined
  const payload = {
    qaReviewerUserId: batchNcrForm.qaReviewerUserId,
    batchExecutionId, activeOrderId, deviationIds: selectedCritical.value.map(row => row.id),
    nonconformanceReason: reason, remark: batchNcrForm.remark.trim() || undefined,
    idempotencyKey: `EDHR_DEVIATION_NCR_SOURCE_${batchExecutionId ?? activeOrderId}_${createSecureUuid()}`, ...ncrFields.capture(), signaturePassword: password
  }
  let isCurrent = batchNcrGuard.capture()
  const submitSession = approvalInvalidation.syncSession()
  let writeSucceeded = false
  batchNcrLoading.value = true
  try {
    const receipt = await createCriticalDeviationReview(payload, { ignoreErrorMessage: true, isRequestContextCurrent: isCurrent , isSuccessReceiptContextCurrent: (() => { const receiptSessionKey = approvalInvalidation.syncSession().key; return () => approvalInvalidation.isCurrent(receiptSessionKey) })()})
    writeSucceeded = true
    if ((payload.batchExecutionId != null ? String(receipt.batchExecutionId) !== String(payload.batchExecutionId) : String(receipt.activeOrderId) !== String(payload.activeOrderId)) || !receipt.activeOrderId) throw new Error('转审已成功，但正式回执缺少本批次的活跃订单身份，请刷新核对')
    const event = approvalInvalidation.captureHandoffReceiptSuccess(submitSession, 'ACTIVE_ORDER', receipt.activeOrderId)
    approvalInvalidation.publishEdhrSuccess(event)
    if (!isCurrent()) return
    batchNcrVisible.value = false
    selectedCritical.value = []
    isCurrent = batchNcrGuard.capture()
    message.success('不合格审批已发起，所选偏差已转审关闭')
    const loaded = await load()
    if (isCurrent() && loaded === false) throw new Error('列表读取失败')
  } catch (error: any) {
    if (!isCurrent()) return
    message.error(writeSucceeded ? `不合格审批已发起，回执校验或列表刷新失败：${error?.message}` : error?.response?.data?.msg || error?.message || '不合格审批发起失败，请重试')
  } finally { if (isCurrent()) batchNcrLoading.value = false }
}
let orderOptionsSerial = 0
const loadOrderOptions = async (search = '') => {
  const serial = ++orderOptionsSerial
  const sessionKey = approvalInvalidation.syncSession().key
  const isCurrent = () => serial === orderOptionsSerial && approvalInvalidation.isCurrent(sessionKey) && createVisible.value
  orderLoading.value = true
  createError.value = ''
  try {
    const data = await getDeviationOrderOptions({ pageNo: 1, pageSize: 50, search })
    if (isCurrent()) orderOptions.value = data.list
  } catch (error: any) {
    if (isCurrent()) {
      orderOptions.value = []
      createError.value = error?.response?.data?.msg || error?.message || '生产订单加载失败'
    }
  } finally { if (isCurrent()) orderLoading.value = false }
}
const openCreate = async () => {
  if (!(await getStandaloneDeviationEligibility())) {
    message.error('当前账号无偏差处理资格，请联系租户管理员核查角色、权限和套餐授权。')
    return
  }
  createError.value = ''
  createForm.idempotencyKey = `EDHR_DEVIATION_${createSecureUuid()}`
  createForm.signaturePassword = ''
  createForm.categoryCodes = []
  createForm.workOrderId = undefined
  orderOptions.value = []
  createFormRef.value?.clearValidate()
  createVisible.value = true
  await loadOrderOptions()
}
const submitCreate = async () => {
  if (!createFormRef.value || !(await createFormRef.value.validate().catch(() => false))) return
  createLoading.value = true
  createError.value = ''
  try {
    await createDeviation({ ...createFields.capture(), ...createForm })
    message.success('偏差已签名发起')
    createVisible.value = false
    await load()
  } catch (error: any) { createError.value = error?.response?.data?.msg || error?.message || '偏差发起失败，请重试' } finally { createLoading.value = false }
}
const applyHistoryEntry = () => {
  if (route.path !== '/mes/pro/feedback/edhr-deviation') return
  const value = route.query.deviationId
  if (value === undefined) return
  if (typeof value !== 'string' || !/^[1-9]\d*$/.test(value) || !Number.isSafeInteger(Number(value))) {
    throw new Error('偏差详情入口编号无效。')
  }
  openDetail(Number(value))
}
watch(() => route.query.deviationId, applyHistoryEntry)
onMounted(() => { applyHistoryEntry(); void load() })

const listColumnFilterDefinitions0 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'level',
    label: '等级',
    type: 'text',
    getValue: (row) => [row.level === 'CRITICAL' ? '重大' : '普通'].join(' ')
  },
  {
    key: 'status',
    label: '状态',
    type: 'text',
    getValue: (row) => [row.status === 'OPEN' ? '未处理' : '已处理'].join(' ')
  }
])
</script>
