<template>
  <el-tooltip :content="disabledReason || '按列表当前生效的筛选和排序导出'">
    <span>
      <el-dropdown :disabled="!!disabledReason" @command="open">
        <el-button :disabled="!!disabledReason">批量导出 Excel<Icon icon="ep:arrow-down" class="ml-5px" /></el-button>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item command="SELECTED" :disabled="recordIds.length === 0">导出已勾选（{{ recordIds.length }} 条）</el-dropdown-item>
            <el-dropdown-item command="FILTERED">{{ hasFilters ? '导出全部筛选结果' : '导出当前列表全部结果' }}（{{ total }} 条，含其他页）</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </span>
  </el-tooltip>
  <el-dialog v-model="visible" title="批量导出 Excel" width="680px" :close-on-click-modal="false" :close-on-press-escape="!busy" :show-close="!busy" :before-close="close">
    <div v-loading="previewing">
      <p>导出模式：{{ preview?.mode === 'SELECTED' ? '已勾选记录' : '全部筛选结果（含其他页）' }}；格式：Excel（.xlsx）</p>
      <p v-if="preview">命中 {{ preview.count }} 条源记录；{{ typeSummary }}。同步上限 {{ preview.maxRecords }} 条。</p>
      <template v-if="preview?.mode === 'FILTERED'">
        <p>已生效筛选：{{ filterSummary }}</p>
        <el-alert v-if="hasDraft" title="筛选面板有未提交的修改，本次按已生效条件导出" type="warning" :closable="false" />
      </template>
      <el-alert v-for="notice in (status?.structureNotices || preview?.structureNotices || [])" :key="notice" :title="notice" type="warning" :closable="false" class="mb-8px" />
      <p>生成后统一保留5分钟，重试不会延长窗口；重取会再次核验权限。</p>
      <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
      <p v-if="status?.expiresAt">文件取件截止：{{ new Date(status.expiresAt).toLocaleString() }}</p>
    </div>
    <template #footer>
      <el-button :disabled="busy" @click="visible = false">关闭</el-button>
      <el-button v-if="!submitted" type="primary" :disabled="!preview?.allowed || previewing" :loading="busy" @click="generate">确认导出</el-button>
      <el-button v-else :disabled="busy || terminal" :loading="busy" type="primary" @click="retry">重试获取</el-button>
    </template>
  </el-dialog>
</template>
<script setup lang="ts">
import { toChineseErrorMessage } from '@/utils/errorMessage'
import { computed, ref } from 'vue'
import { factLabels, factOptions } from '../shared/facts'
import type { TableQuickFilterDefinition } from '@/hooks/web/useTableQuickFilter'
import { ElMessage } from 'element-plus'
import download from '@/utils/download'
import { previewExcelExport, fetchExcelExport, getExcelExportStatus, type ExportPreview, type ExportStatus } from '@/api/dcc/registrationCertificate/excelExport'
import type { DccRegistrationCertificatePageReqVO } from '@/api/dcc/registrationCertificate'
import { labels } from './listModel'
import { cloneExportQuery, exportQueryKey } from './exportScope'
const props = defineProps<{ directoryPath?: string; filterDefinitions: TableQuickFilterDefinition[]; query: DccRegistrationCertificatePageReqVO; draft: DccRegistrationCertificatePageReqVO; recordIds: (number | string)[]; total: number; disabledReason: string }>()
const visible = ref(false), busy = ref(false), previewing = ref(false), submitted = ref(false)
const preview = ref<ExportPreview>(), status = ref<ExportStatus>(), error = ref('')
const confirmedQuery = ref<DccRegistrationCertificatePageReqVO>({})
const confirmedDirectoryPath = ref('')
const hasFilters = computed(() => exportQueryKey(props.query) !== '{}')
const hasDraft = computed(() => exportQueryKey(props.draft, true) !== exportQueryKey(confirmedQuery.value, true))
const typeNames: Record<string,string> = { DOMESTIC: '国内注册证', CE: 'CE证书', FDA: 'FDA证书' }
const typeSummary = computed(() => Object.entries(preview.value?.types || {}).map(([key, count]) => `${typeNames[key] || key} ${count}条`).join('，'))
const filterNames: Record<string,string> = { ceRevision: '证书修订版本', ceCertificateNo: 'CE证书编号', ceIssueStart: '证书签发起始日期', ceIssueEnd: '证书签发截止日期', listingStart: '列名起始日期', listingEnd: '列名截止日期', reminder: '提醒状态', hasProjectCode: '项目代码', hasRegistrationFile: '注册证文件', certificateType: '注册证类型', productName: '产品', classification: '分类', firstObtainedStart: '首次获证起', firstObtainedEnd: '首次获证止', approvalStart: '批准日期起', approvalEnd: '批准日期止', effectiveStart: '生效日期起', effectiveEnd: '生效日期止', expiryStart: '有效期起', expiryEnd: '有效期止', ownerCompanyName: '所属公司', listFilters: '快捷筛选', fieldFilters: '分类组合条件' }
const filterSummary = computed(() => {
  try {
    const query = JSON.parse(exportQueryKey(confirmedQuery.value))
    const operators: Record<string, string> = { contains: '包含', eq: '等于', in: '属于', between: '介于', gte: '不早于', lte: '不晚于' }
    const describe = (key: string, value: unknown, operator = 'eq', end?: unknown): string => {
      if (key === 'projectCodeId') return '仅导出当前关联项目范围'
      if (key === 'productMasterId') return '仅导出当前关联产品范围'
      if (key === 'ownerCompanyId') return '仅导出当前关联公司范围'
      const definition = props.filterDefinitions.find(item => item.key === key)
      const label = definition?.label || filterNames[key] || factLabels[key]
      if (!label || !operators[operator]) return '部分筛选条件无法展示，请返回列表核对'
      const options = definition?.options || factOptions(key, query.certificateType || 'DOMESTIC')
      const display = (item: unknown): string => {
        const option = options.find(option => String(option.value) === String(item))
        if (option) return option.label
        if (key === 'certificateType') return typeNames[String(item)] || '注册证类型无法展示，请返回列表核对'
        if (options.length || definition?.type === 'select') return '所选条件无法展示，请返回列表核对'
        if (typeof item === 'boolean') return item ? '是' : '否'
        return String(item)
      }
      return `${label}${operators[operator]}：${Array.isArray(value) ? value.map(display).join('、') : display(value)}${end === undefined ? '' : ' 至 ' + display(end)}`
    }
    return Object.entries(query).flatMap(([key, value]) => {
      if (key === 'directoryId') return [confirmedDirectoryPath.value]
      if (key === 'keyword') return ['关键字 ' + value]
      if (key === 'combinedFilters') return Object.entries(value as Record<string, string[]>).map(([field, values]) => {
        const base = field.replace(/(Start|End)$/, '')
        const range = field.endsWith('Start') ? '起' : field.endsWith('End') ? '止' : ''
        if (field === 'ownerCompanyId') return '所属公司 ' + values.length + ' 家'
        return (labels[base] ?? base) + range + ' ' + values.map(item => typeNames[item] || item).join('、')
      })
      if (key === 'fieldFilters') return Object.entries(value as Record<string, unknown>).map(([field, fact]) => describe(field, fact, ['ownProduct', 'entrustedProduction', 'selfProduction'].includes(field) ? 'eq' : 'contains'))
      if (key === 'listFilters') return JSON.parse(String(value)).map((condition: { key: string; operator: string; value: unknown; valueEnd?: unknown }) => describe(condition.key, condition.value, condition.operator, condition.valueEnd))
      return [describe(key, value, key.endsWith('Start') ? 'gte' : key.endsWith('End') ? 'lte' : (['ceRevision', 'ceCertificateNo'].includes(key) || props.filterDefinitions.find(item => item.key === key)?.type === 'text') ? 'contains' : 'eq')]
    }).join('；') || '未设置筛选，导出当前列表全部结果'
  } catch (cause) {
    console.error('导出筛选摘要解析失败', { errorType: cause instanceof Error ? cause.name : typeof cause })
    return '部分筛选条件无法展示，请返回列表核对'
  }
})
const terminal = computed(() => status.value && ['FAILED', 'EXPIRED', 'INVALID'].includes(status.value.state))
const close = (done: () => void) => { if (!busy.value) done() }
const reason = (e: unknown) => toChineseErrorMessage(e instanceof Error ? e.message : String(e))
const open = async (mode: ExportPreview['mode']) => {
  // An unknown or running request keeps its identity; a completed export permits a new explicit scope.
  if (submitted.value && (!status.value || status.value.state === 'GENERATING')) { visible.value = true; return }
  confirmedQuery.value = cloneExportQuery(props.query)
  confirmedDirectoryPath.value = props.directoryPath || '当前产品目录'
  visible.value = true; error.value = ''; status.value = undefined; preview.value = undefined; submitted.value = false; previewing.value = true
  try {
    preview.value = await previewExcelExport(mode, confirmedQuery.value, mode === 'SELECTED' ? props.recordIds : [])
    if (!preview.value.allowed) error.value = toChineseErrorMessage(preview.value.reason)
  } catch (e) { error.value = reason(e) }
  finally { previewing.value = false }
}
const receive = async (retrieval: boolean) => {
  if (!preview.value || busy.value) return
  busy.value = true; error.value = ''
  try {
    const result = await fetchExcelExport(preview.value, retrieval)
    download.excel(result.blob, result.fileName)
    ElMessage.success(`本次导出 ${result.exported} 条，跳过 ${result.skipped} 条`)
    status.value = await getExcelExportStatus(preview.value.requestId)
  } catch (e) { error.value = `${reason(e)}。可沿用原请求重试获取，或关闭后稍后重取。` }
  finally { busy.value = false }
}
const generate = async () => { submitted.value = true; await receive(false) }
const retry = async () => {
  if (!preview.value || busy.value) return
  busy.value = true; error.value = ''
  try {
    status.value = await getExcelExportStatus(preview.value.requestId)
    if (status.value.state === 'GENERATING') { error.value = 'Excel正在生成，请稍后重试获取'; return }
    if (status.value.state === 'CONFIRMED') { submitted.value = false; error.value = '请求尚未受理，请重新确认导出'; return }
    if (terminal.value) { error.value = toChineseErrorMessage(status.value.reason); return }
  } catch (e) { error.value = reason(e); return }
  finally { busy.value = false }
  await receive(true)
}
</script>
