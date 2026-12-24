<template>
  <el-dialog
    v-model="visible"
    title="文件一致性检查"
    width="94%"
    top="3vh"
    append-to-body
    :close-on-click-modal="false"
    :close-on-press-escape="!busy"
    :show-close="!busy"
    destroy-on-close
  >
    <section v-loading="busy" class="record-check">
      <div class="heading"
        ><strong>{{ route?.code }} · {{ route?.name }}</strong>
        <span v-if="choices">项目 {{ choices.project }}</span>
        <span>按选定版本核对。只保存勾选项到草稿，不审批、不生效，不改已有订单。</span>
      </div>
      <el-alert
        v-if="choices && (!choices.routes.length || !choices.regulations.length)"
        type="error"
        :closable="false"
        title="本项目缺少可检查的路线或规程版本，请先建立草稿。"
      />
      <div class="inputs">
        <label
          >工艺流程版本
          <el-select
            v-model="routeVersion"
            aria-label="工艺流程版本"
            placeholder="选择生效版本或草稿"
            @change="resetResult"
          >
            <el-option v-for="v in choices?.routes" :key="v.id" :label="label(v)" :value="v.id" />
          </el-select>
        </label>
        <label
          >检验规程版本
          <el-select
            v-model="qaVersion"
            aria-label="检验规程版本"
            placeholder="选择生效版本或草稿"
            @change="resetResult"
          >
            <el-option
              v-for="v in choices?.regulations"
              :key="v.id"
              :label="label(v)"
              :value="v.id"
            />
          </el-select>
        </label>
        <label
          >生产批记录（Word）<input type="file" accept=".doc,.docx" @change="pick($event, true)"
        /></label>
        <label
          >检验记录（Word）<input type="file" accept=".doc,.docx" @change="pick($event, false)"
        /></label>
        <el-button type="primary" :disabled="!ready || busy" @click="preview">{{
          report || receipt ? '重新检查' : '开始检查'
        }}</el-button>
      </div>
      <el-alert v-if="receipt" type="success" :closable="false" :title="savedMessage" />
      <template v-if="report">
        <div class="summary">
          <strong>工序 {{ stepCount }} 道 · 检验项目 {{ checkCount }} 项</strong>
          <span v-for="name in statuses" :key="name">{{ name }} {{ counts[name] || 0 }}</span>
          <el-button link type="primary" @click="exportReport">导出差异报告</el-button>
        </div>
        <div class="filters">
          <el-select v-model="status" aria-label="差异状态" style="width: 140px">
            <el-option
              v-for="v in ['只看差异', '全部', '可应用', '已选择', ...statuses]"
              :key="v"
              :value="v"
            />
          </el-select>
          <el-select v-model="category" aria-label="比对范围" style="width: 145px">
            <el-option v-for="v in categories" :key="v" :value="v" />
          </el-select>
          <el-input
            v-model="keyword"
            clearable
            placeholder="搜索工序、项目、编码或原文"
            style="width: 245px"
          />
          <span
            >{{
              filtered.length
            }}
            条。展开位置查看原文。冲突及依赖不明确的项目须在对应编辑器核定。</span
          >
        </div>
        <div class="grid">
          <table>
            <thead
              ><tr
                ><th style="width: 58px">应用</th><th style="width: 75px">状态</th
                ><th style="width: 16%">工序 / 项目</th> <th style="width: 26%">文件值与原文</th
                ><th style="width: 22%">系统当前值</th><th>处理说明</th></tr
              ></thead
            >
            <tbody>
              <tr v-for="row in filtered" :key="row.id" :class="{ chosen: chosen[row.id] }">
                <td
                  ><el-checkbox
                    v-if="row.action"
                    :model-value="!!chosen[row.id]"
                    :aria-label="`应用${row.process}${row.field}`"
                    :disabled="!allowed(row)"
                    @change="toggle(row, Boolean($event))"
                /></td>
                <td
                  ><el-tag :type="tone(row.status)" size="small">{{ row.status }}</el-tag></td
                >
                <td
                  ><small>{{ row.category }} · {{ row.process }}</small
                  ><br />{{ row.field }}</td
                >
                <td
                  >{{ row.document }}
                  <details v-if="row.original"
                    ><summary>{{ row.location }}</summary
                    ><div class="original">{{ row.original }}</div></details
                  >
                  <small v-else>{{ row.location }}</small>
                </td>
                <td>{{ row.current }}</td
                ><td
                  >{{ row.reason }}
                  <small v-if="row.action && !allowed(row)">缺少对应草稿编辑权限</small>
                  <template v-if="row.action === 'MATERIAL_ADD' && chosen[row.id]">
                    <el-select
                      v-model="chosen[row.id].direction"
                      placeholder="确认物料方向"
                      aria-label="物料方向"
                    >
                      <el-option label="必需输入" value="INPUT" /><el-option
                        label="必需输出"
                        value="OUTPUT"
                      />
                    </el-select>
                    <el-input-number
                      v-if="chosen[row.id].direction === 'OUTPUT'"
                      v-model="chosen[row.id].factor"
                      :min="0.000001"
                      v-decimal-display
                      :precision="6"
                      aria-label="输出系数"
                      placeholder="输出系数"
                    />
                  </template>
                </td>
              </tr>
            </tbody>
          </table>
          <el-empty v-if="!filtered.length" description="当前筛选范围没有记录" :image-size="64" />
        </div>
      </template>
      <el-empty
        v-else-if="!receipt"
        description="请选择两个版本和对应的生产批记录、检验记录。以文件正文中的项目依据核对归属。"
        :image-size="88"
      />
    </section>
    <template #footer>
      <div class="footer">
        <span v-if="report"
          >已选 {{ selected.length }} 项（包括已隐藏的勾选项） ·
          记录字段相符不代表接受标准已批准</span
        >
        <el-input
          v-if="needsVersion"
          v-model="newVersion"
          style="width: 215px"
          placeholder="新检验规程草稿版本号"
        />
        <el-button :disabled="busy" @click="visible = false">关闭</el-button>
        <el-button type="primary" :disabled="busy || !canSave" @click="save"
          >生成变更草稿</el-button
        >
      </div>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { vDecimalDisplay } from '@/directives/decimalDisplay'
import { ElMessageBox } from 'element-plus'
import { checkPermi } from '@/utils/permission'
import type { ProRouteVO } from '@/api/mes/pro/route'
import {
  getCheckChoices,
  inspectRecords,
  saveRecordChanges,
  type CheckVersion,
  type CheckReceipt,
  type CheckReport,
  type RecordDifference,
  type RecordCheckChoices
} from '@/api/mes/pro/route/recordCheck'

const emit = defineEmits<{ changed: [] }>()
const visible = ref(false)
const busy = ref(false)
const route = ref<ProRouteVO>()
const choices = ref<RecordCheckChoices>()
const routeVersion = ref('')
const qaVersion = ref('')
const newVersion = ref('')
const production = shallowRef<File>()
const inspection = shallowRef<File>()
const report = shallowRef<CheckReport>()
const receipt = ref<CheckReceipt>()
const chosen = ref<Record<number, { id: number; direction?: string; factor?: number }>>({})
const statuses = ['新增', '删除', '修改', '冲突', '一致']
const status = ref('只看差异')
const category = ref('全部类别')
const keyword = ref('')
const label = (v: CheckVersion) => `${v.number} · ${v.draft ? '草稿' : '当前生效'}`
const tone = (s: string) =>
  s === '一致'
    ? 'success'
    : s === '冲突' || s === '删除'
      ? 'danger'
      : s === '修改'
        ? 'warning'
        : 'primary'
const ready = computed(
  () => routeVersion.value && qaVersion.value && production.value && inspection.value
)
const rows = computed(() => report.value?.rows ?? [])
const categories = computed(() => ['全部类别', ...new Set(rows.value.map((r) => r.category))])
const counts = computed(() =>
  Object.fromEntries(statuses.map((s) => [s, rows.value.filter((r) => r.status === s).length]))
)
const stepCount = computed(
  () => rows.value.filter((r) => r.category === '工序' && r.original).length
)
const checkCount = computed(
  () => rows.value.filter((r) => r.category === '检验项目' && r.original).length
)
const selected = computed(() => rows.value.filter((r) => chosen.value[r.id]))
const qaDraft = computed(
  () => choices.value?.regulations.find((v) => v.id === qaVersion.value)?.draft
)
const routeDraft = computed(
  () => choices.value?.routes.find((v) => v.id === routeVersion.value)?.draft
)
const needsVersion = computed(
  () => !qaDraft.value && selected.value.some((r) => r.action.startsWith('QA_'))
)
const allowed = (row: RecordDifference) =>
  row.action.startsWith('QA_')
    ? checkPermi(['mes:qc-template:update'])
    : checkPermi(['mes:pro-route:update']) &&
      checkPermi(['mes:pro-route:version-update']) &&
      (routeDraft.value || checkPermi(['mes:pro-route:version-create'])) &&
      (row.action !== 'MATERIAL_ADD' || checkPermi(['mes:pro-route:batch-record-config:update']))
const canSave = computed(
  () =>
    !!report.value &&
    selected.value.length > 0 &&
    (!needsVersion.value || !!newVersion.value.trim()) &&
    selected.value.every((row) => {
      const change = chosen.value[row.id]
      return (
        row.action !== 'MATERIAL_ADD' ||
        change.direction === 'INPUT' ||
        (change.direction === 'OUTPUT' && Number(change.factor) > 0)
      )
    })
)
const savedMessage = computed(() => {
  const r = receipt.value
  if (!r) return ''
  return `已保存 ${r.count} 项：${[r.routeDraft && '路线草稿 ' + r.routeDraft, r.regulationDraft && '检验规程草稿 ' + r.regulationDraft].filter(Boolean).join('、')}。未提交审批，请重新检查。`
})
const filtered = computed(() =>
  rows.value.filter((row) => {
    if (category.value !== '全部类别' && category.value !== row.category) return false
    if (status.value === '只看差异' && row.status === '一致') return false
    if (status.value === '可应用' && !row.action) return false
    if (status.value === '已选择' && !chosen.value[row.id]) return false
    if (statuses.includes(status.value) && status.value !== row.status) return false
    return [row.field, row.process, row.original, row.current, row.document]
      .join(' ')
      .toLowerCase()
      .includes(keyword.value.trim().toLowerCase())
  })
)
const toggle = (row: RecordDifference, checked: boolean) => {
  if (checked) chosen.value[row.id] = { id: row.id }
  else delete chosen.value[row.id]
}
const resetResult = () => {
  report.value = undefined
  receipt.value = undefined
  chosen.value = {}
  keyword.value = ''
  status.value = '只看差异'
  category.value = '全部类别'
  newVersion.value = ''
}
const pick = (event: Event, pp: boolean) => {
  const file = (event.target as HTMLInputElement).files?.[0]
  if (pp) production.value = file
  else inspection.value = file
  resetResult()
}
const open = async (row: ProRouteVO) => {
  if (!row.id) throw new Error('请选择具体路线')
  resetResult()
  route.value = row
  choices.value = undefined
  routeVersion.value = qaVersion.value = ''
  inspection.value = production.value = undefined
  visible.value = busy.value = true
  try {
    choices.value = await getCheckChoices(row.id)
  } finally {
    busy.value = false
  }
}
defineExpose({ open })
const form = () => {
  if (!production.value || !inspection.value) throw new Error('请选择两个记录文件')
  const data = new FormData()
  data.set('routeVersion', routeVersion.value)
  data.set('qaVersion', qaVersion.value)
  data.set('production', production.value)
  data.set('inspection', inspection.value)
  return data
}
const preview = async () => {
  busy.value = true
  resetResult()
  try {
    report.value = await inspectRecords(form())
  } finally {
    busy.value = false
  }
}
const save = async () => {
  if (!canSave.value || !report.value || !route.value?.id) return
  const names = selected.value.map((r) => `${r.status} ${r.process} · ${r.field}`).join('；')
  const decision = await ElMessageBox.confirm(
    `${report.value.project}，路线 ${report.value.route} / 规程 ${report.value.regulation}。确认将以下 ${selected.value.length} 项写入草稿？${names}`,
    '核对变更范围',
    { confirmButtonText: '确认保存草稿', cancelButtonText: '返回核对', type: 'warning' }
  ).catch((reason) => {
    if (reason !== 'cancel' && reason !== 'close') throw reason
  })
  if (decision !== 'confirm') return
  busy.value = true
  try {
    const data = form()
    data.set(
      'selection',
      JSON.stringify({
        fingerprint: report.value.fingerprint,
        newRegulationVersion: newVersion.value.trim(),
        selections: Object.values(chosen.value)
      })
    )
    const saved = await saveRecordChanges(data)
    resetResult()
    receipt.value = saved
    emit('changed')
    const updated = await getCheckChoices(route.value.id)
    choices.value = updated
    if (saved.routeDraft)
      routeVersion.value =
        updated.routes.find((v) => v.draft && v.number === saved.routeDraft)?.id ?? ''
    if (saved.regulationDraft)
      qaVersion.value =
        updated.regulations.find((v) => v.draft && v.number === saved.regulationDraft)?.id ?? ''
  } finally {
    busy.value = false
  }
}
const exportReport = () => {
  const r = report.value
  if (!r) return
  const data = [
    ['项目', r.project, '路线', r.route, '规程', r.regulation],
    ['生产记录', production.value?.name, 'SHA256', r.productionHash],
    ['检验记录', inspection.value?.name, 'SHA256', r.inspectionHash],
    ['类别', '工序', '项目', '状态', '文件位置', '原文', '文件值', '系统值', '处理说明', '已选择'],
    ...r.rows.map((x) => [
      x.category,
      x.process,
      x.field,
      x.status,
      x.location,
      x.original,
      x.document,
      x.current,
      x.reason,
      chosen.value[x.id] ? '是' : '否'
    ])
  ]
  const csv = data
    .map((cols) =>
      cols
        .map(
          (v) =>
            `"${String(v ?? '')
              .replace(/^(?=\s*[=+@-])/, "'")
              .replace(/"/g, '""')}"`
        )
        .join(',')
    )
    .join('\r\n')
  const href = URL.createObjectURL(new Blob(['\uFEFF', csv], { type: 'text/csv;charset=utf-8' }))
  const link = document.createElement('a')
  link.href = href
  link.download = `${r.project}-文件一致性检查-${r.route}.csv`
  link.click()
  URL.revokeObjectURL(href)
}
</script>

<style scoped>
.record-check {
  min-height: 270px;
  color: var(--el-text-color-primary);
}
.heading,
.summary,
.filters,
.footer {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
}
.heading span,
.filters span,
.footer span,
small {
  color: var(--el-text-color-regular);
  font-size: 13px;
}
.heading strong {
  font-size: 16px;
}
.inputs {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr)) auto;
  align-items: end;
  gap: 16px;
  margin: 16px 0;
}
.inputs label {
  display: grid;
  gap: 6px;
  min-width: 0;
}
input[type='file'] {
  min-width: 0;
  height: 32px;
  font-size: 13px;
}
input::file-selector-button {
  padding: 6px 10px;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border: 1px solid var(--el-color-primary-light-7);
  border-radius: 4px;
  cursor: pointer;
}
.summary {
  padding: 10px 12px;
  background: var(--el-fill-color-light);
}
.summary button {
  margin-left: auto;
}
.filters {
  margin: 12px 0;
}
.grid {
  max-height: 49vh;
  overflow: auto;
  border: 1px solid var(--el-border-color-lighter);
}
table {
  width: 100%;
  min-width: 940px;
  table-layout: fixed;
  border-spacing: 0;
}
th,
td {
  padding: 9px;
  line-height: 1.55;
  text-align: left;
  vertical-align: top;
  overflow-wrap: anywhere;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
th {
  position: sticky;
  top: 0;
  z-index: 2;
  background: var(--el-fill-color-light);
}
.chosen,
tr:hover {
  background: var(--el-color-primary-light-9);
}
summary {
  cursor: pointer;
  color: var(--el-color-primary);
  font-size: 13px;
}
.original {
  white-space: pre-wrap;
}
.footer {
  justify-content: flex-end;
}
.footer span {
  margin-right: auto;
}
@media (max-width: 1050px) {
  .inputs {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
