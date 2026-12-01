<template>
  <ContentWrap>
    <el-alert v-if="source.description" :title="source.description" type="info" :closable="false" class="mb-12px" />
    <el-form inline @submit.prevent="search">
      <el-form-item v-for="field in source.fields" :key="field.key" :label="field.label" :required="field.required">
        <el-select v-if="field.options" v-model="query[field.key]" class="!w-240px" clearable>
          <el-option v-for="option in field.options" :key="option.value" v-bind="option" />
        </el-select>
        <el-date-picker v-else-if="field.type === 'datetime'" v-model="query[field.key]" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" format="YYYY-MM-DD HH:mm:ss" clearable :placeholder="`请选择${field.label}`" />
        <el-input v-else v-model="query[field.key]" clearable :placeholder="`请输入${field.label}`" @keyup.enter="search" />
      </el-form-item>
      <el-form-item><el-button type="primary" :loading="loading" @click="search">查询</el-button></el-form-item>
    </el-form>
    <el-alert v-if="error" :title="error" type="error" :closable="false" class="mb-12px" />
    <el-alert v-else-if="auditDisabled" title="审计未启用：当前运行模式关闭了统一 GxP 审计。" type="warning" :closable="false" class="mb-12px" />
    <el-alert v-else-if="!queried" title="请输入查询条件，查看对应业务对象的历史日志。" type="info" :closable="false" class="mb-12px" />
    <el-table :data="rows" v-loading="loading" border max-height="640">
      <el-table-column v-for="key in columns" :key="key" :prop="key" :label="columnLabels[key] || businessFieldLabel(key)" min-width="160" show-overflow-tooltip>
        <template #default="{ row }">{{ cellText(key, row[key]) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="90" fixed="right">
        <template #default="{ row }"><el-button link type="primary" @click="showDetail(row)">详情</el-button></template>
      </el-table-column>
    </el-table>
    <Pagination v-if="queried && total > 0" v-model:page="query.pageNo" v-model:limit="query.pageSize" :total="total" @pagination="changePage" />
  </ContentWrap>
  <Dialog v-model="detailVisible" :title="`${source.label}详情`" width="min(1100px, 95vw)">
    <div v-loading="detailLoading">
    <ReadableData v-if="detail" :source="readableDetail" title="完整操作记录" />
    </div>
  </Dialog>
</template>
<script setup lang="ts">
import { hasPermission } from '@/directives/permission/hasPermi'
import ReadableData from '@/components/BusinessData/ReadableData.vue'
import { formatDate } from '@/utils/formatTime'
import { businessValueLabel, businessFieldLabel } from '@/views/mes/pro/processpool/components/businessEvidenceDisplay'
import type { LogSource } from './logSourceTypes'
import { getGxpAuditRuntimeMode } from '@/api/system/gxpAuditMode'
const props = defineProps<{ source: LogSource }>()
const route = useRoute()
const auditDisabled = ref(false), detailLoading = ref(false)
const permitted = computed(() => !props.source.permissions.length || hasPermission(props.source.permissions))
const query = reactive<Record<string, any>>({ pageNo: 1, pageSize: 20 })
const rows = ref<Record<string, any>[]>([])
const total = ref(0), loading = ref(false), queried = ref(false), error = ref('')
const detail = ref<Record<string, any>>(), detailVisible = ref(false)
const columnLabels: Record<string, string> = {
  requestId: '申请编号', businessFileId: '业务文件编号', eventKey: '事件标识',
  id: '记录编号', eventId: '事件编号', eventNo: '事件单号', operationId: '操作编号',
  operationType: '操作类型', eventType: '事件类型', actionName: '操作名称', action: '操作内容',
  content: '内容', summary: '摘要', reason: '操作原因',
  operatorName: '操作人', actorName: '操作人', actorDisplayName: '操作人', userName: '操作人',
  operatorUsername: '操作账号', actorUsername: '操作账号', username: '操作账号', userNickname: '用户',
  resultStatus: '操作结果', result: '结果', status: '状态', success: '是否成功',
  occurredAt: '发生时间', serverOccurredAt: '服务器记录时间', createTime: '创建时间',
  operationTime: '操作时间', operatorTime: '操作时间', beginTime: '开始时间', endTime: '结束时间',
  actorUserId: '操作人编号', operatorUserId: '操作人编号', actorId: '操作人编号', userId: '用户编号',
  bizId: '业务编号', businessId: '业务编号', objectId: '对象编号', objectType: '对象类型',
  logType: '日志类型', recordCategory: '记录类型', moduleName: '操作模块', fileName: '文件名称',
  scheduleOrderId: '排产工单编号', batchExecutionId: '批次执行编号', executionId: '执行编号',
  itemType: '变更对象', flowInstanceId: '流程实例编号', grantId: '授权编号'
}
const resultLabels: Record<string, string> = { SUCCESS: '成功', FAILED: '失败', FAILURE: '失败', CANCELED: '已取消', CANCELLED: '已取消', BLOCKED: '已拦截' }
const summaryKeys = ['id', 'operationType', 'eventType', 'actionName', 'action', 'content', 'reason', 'operatorName', 'actorName', 'actorDisplayName', 'operatorUsername', 'resultStatus', 'occurredAt', 'serverOccurredAt', 'createTime']
const columns = computed(() => {
  const keys = [...new Set(rows.value.flatMap(row => Object.keys(row)))]
  return [...summaryKeys.filter(key => keys.includes(key)), ...keys.filter(key => !summaryKeys.includes(key))]
    .filter(key => rows.value.some(row => row[key] != null && row[key] !== '' && typeof row[key] !== 'object')).slice(0, 12)
})
const cellText = (key: string, value: unknown) => {
  if (value == null) return '—'
  if (['resultStatus', 'result', 'status'].includes(key) && typeof value === 'string' && resultLabels[value]) return resultLabels[value]
  if (/(Time|At)$/.test(key) && (typeof value === 'string' || typeof value === 'number')) {
    const date = new Date(value)
    return Number.isNaN(date.getTime()) ? String(value) : formatDate(date)
  }
  return businessValueLabel(key, value)
}
// Format only declared timestamp fields for the readable view; raw evidence stays unchanged.
const detailTimeFields = new Set(['occurredAt', 'serverOccurredAt', 'createTime', 'operationTime', 'operatorTime', 'beginTime', 'endTime', 'issuedAt', 'expiresAt'])
const readableDetail = computed(() => detail.value ? JSON.stringify(detail.value, (key, value) => {
  if (detailTimeFields.has(key) && (typeof value === 'number' || typeof value === 'string')) {
    const date = new Date(value)
    return Number.isNaN(date.getTime()) ? value : formatDate(date)
  }
  return value
}, 2) : undefined)
let loadedQuery: Record<string, any> | undefined
let querySequence = 0, detailSequence = 0
const assertPermission = () => {
  if (props.source.permissions.length && !hasPermission(props.source.permissions)) throw new Error('当前账号无权查询此日志来源')
}
const load = async () => {
  const source = props.source
  const sequence = ++querySequence
  ++detailSequence
  loadedQuery = undefined
  rows.value = []; total.value = 0; error.value = ''; detailVisible.value = false; detail.value = undefined
  detailLoading.value = false
  loading.value = true
  auditDisabled.value = false
  queried.value = false
  try {
    assertPermission()
    for (const field of props.source.fields ?? []) {
      if (field.required && !String(query[field.key] ?? '').trim()) throw new Error(`请输入${field.label}`)
    }
    if (source.audit) {
      const mode = await getGxpAuditRuntimeMode()
      if (sequence !== querySequence) return
      assertPermission()
      if (typeof mode.auditEnabled !== 'boolean') throw new Error('审计运行模式响应无效')
      if (!mode.auditEnabled) { auditDisabled.value = true; return }
    }
    if (!props.source.read) throw new Error('未配置日志查询来源')
    const params = Object.fromEntries(Object.entries(query).filter(([, value]) => value !== '' && value != null))
    const result = await props.source.read(params)
    if (sequence !== querySequence) return
    assertPermission()
    if (!Array.isArray(result?.list) || !Number.isFinite(result.total) || result.total < 0 || result.list.some(row => !row || typeof row !== 'object' || Array.isArray(row))) throw new Error('日志分页响应无效')
    rows.value = result.list; total.value = result.total; loadedQuery = { ...params }; queried.value = true
  } catch (cause) {
    if (sequence === querySequence) error.value = cause instanceof Error ? cause.message : '日志查询失败，请检查权限及服务状态'
  } finally { if (sequence === querySequence) loading.value = false }
}
const changePage = async () => {
  if (!loadedQuery) return
  const pageNo = query.pageNo, pageSize = query.pageSize
  for (const key of Object.keys(query)) delete query[key]
  Object.assign(query, loadedQuery, { pageNo, pageSize })
  await load()
}
const search = async () => { query.pageNo = 1; await load() }
const showDetail = async (row: Record<string, any>) => {
  const sequence = ++detailSequence, queryAtOpen = querySequence
  detail.value = undefined; detailVisible.value = false; error.value = ''
  try {
    assertPermission()
    if (!loadedQuery || !rows.value.includes(row)) throw new Error('请重新查询日志后查看详情')
    detailLoading.value = true; detailVisible.value = true
    const result = props.source.detail ? await props.source.detail(row, loadedQuery!) : row
    if (sequence !== detailSequence || queryAtOpen !== querySequence) return
    assertPermission()
    if (!result || typeof result !== 'object') throw new Error('日志详情不存在或不可见')
    detail.value = result; detailVisible.value = true
  } catch (cause) {
    if (sequence === detailSequence && queryAtOpen === querySequence) {
      detailVisible.value = false
      error.value = cause instanceof Error ? cause.message : '日志详情读取失败'
    }
  } finally { if (sequence === detailSequence) detailLoading.value = false }
}
watch([() => props.source, permitted], async () => {
  ++querySequence; ++detailSequence
  rows.value = []; total.value = 0; loadedQuery = undefined
  loading.value = false; detailLoading.value = false; detailVisible.value = false; detail.value = undefined
  queried.value = false; auditDisabled.value = false; error.value = ''
  for (const key of Object.keys(query)) delete query[key]
  query.pageNo = 1; query.pageSize = 20
  if (!permitted.value) { error.value = '当前账号无权查询此日志来源'; return }
  for (const field of props.source.fields ?? []) query[field.key] = typeof route.query[field.key] === 'string' ? route.query[field.key] : ''
  if ((props.source.fields ?? []).every(field => !field.required || query[field.key])) await load()
}, { immediate: true })
onBeforeUnmount(() => { ++querySequence; ++detailSequence })
</script>
