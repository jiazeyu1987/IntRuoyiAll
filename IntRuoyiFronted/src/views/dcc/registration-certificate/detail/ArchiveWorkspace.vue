<template>
  <el-skeleton v-if="loading" :rows="8" animated />
  <el-alert v-else-if="error" type="error" :title="error" :closable="false">
    <el-button link type="primary" @click="load">重新读取档案</el-button>
  </el-alert>
  <div v-else-if="archive && snapshot && data && view" class="workspace">
    <el-alert v-if="relatedError" :title="relatedError" type="warning" class="mb-12px" :closable="false" />
    <div :ref="el => setGroup('顶部摘要', el)" class="heading">
      <div class="identity">
        <div class="product"><el-tag effect="plain">{{ data.type === 'DOMESTIC' ? '国内' : data.type }}</el-tag>
          <h2>{{ data.title || '—' }}</h2>
          <el-tag :type="statusType">{{ data.status }}</el-tag>
        </div>
        <div v-if="data.subtitle" class="subtitle">{{ data.subtitle }}</div>
        <div v-if="!data.exempt" class="number">
          {{ data.numberLabel }} <strong>{{ data.number || '—' }}</strong>
          <el-button v-if="data.number" link type="primary" @click="copyNumber">复制</el-button>
        </div>
      </div>
      <div class="version-selection">
        <el-select :model-value="selectionKey" aria-label="查看历史快照" @change="switchSnapshot">
          <el-option v-for="option in options" :key="option.key" :label="option.label" :value="option.key" />
        </el-select>
        <el-button v-if="(historical || pending) && current" link type="primary" @click="returnCurrent">返回当前详情</el-button>
      </div>
    </div>
    <el-alert v-if="historical" :title="(pending ? '正在查看生效前快照 · ' : '正在查看历史快照 · ') + dateTime(snapshot.recordedAt, '未记录建档时点')" type="info" class="mb-12px" :closable="false" />
    <el-alert v-else-if="pending" title="该版本尚未生效，当前证件及适用批件保持原状。" type="warning" :closable="false" class="mb-12px" />
    <slot name="summary" :certificate-facts="data.facts" :primary="data.primary"></slot>
    <el-alert v-if="data.unrecordedProjects" type="info" :closable="false" class="mb-12px"
      title="该快照记录了项目关联，但未保存当时的项目代码文本。" />
    <el-tabs v-model="tab" class="detail-tabs" data-testid="registration-certificate-detail-tabs">
      <el-tab-pane label="证件详情" name="basic">
        <div class="columns">
          <div class="field-pane">
            <div class="locator">
              <el-input v-model="keyword" clearable placeholder="搜索字段名或内容" aria-label="搜索字段名或内容" />
              <el-select v-model="location" placeholder="定位分组" aria-label="定位分组" @change="locate">
                <el-option v-for="title in locations" :key="title" :label="title" :value="title" />
              </el-select>
            </div>
            <el-button v-if="keyword.trim() && showSummary" link type="primary" class="mb-12px"
              @click="locate('顶部摘要')">查看顶部摘要中的匹配项</el-button>
            <el-empty v-if="!locations.length" description="未找到匹配字段" />
            <el-card v-for="g in matching" :key="g.title" :ref="el => setGroup(g.title, el)" shadow="never" class="group">
              <template #header><strong>{{ g.title }}</strong></template>
              <dl>
                <div v-for="field in g.fields" :key="field.key" :class="{ wide: field.text.length > 35 || field.text.includes('\n') }">
                  <dt>{{ field.label }}</dt>
                  <dd>
                    <a v-if="field.link" :href="field.link" target="_blank" rel="noopener noreferrer">{{ field.text }}</a>
                    <template v-else>{{ field.text }}</template>
                  </dd>
                </div>
              </dl>
            </el-card>
            <el-card v-if="showRecords" :ref="el => setGroup('CE 证书记录', el)" shadow="never" class="group">
              <template #header>CE 证书记录</template>
              <el-table :data="data.revisionRows" empty-text="未记录 Rev.">
                <el-table-column label="Rev."><template #default="{ row }">{{ row.revision || '—' }}</template></el-table-column>
                <el-table-column label="证书编号"><template #default="{ row }">{{ row.certificateNo || '—' }}</template></el-table-column>
                <el-table-column label="签发日期"><template #default="{ row }">{{ date(row.issueDate) }}</template></el-table-column>
              </el-table>
            </el-card>
            <div v-if="showProducts" :ref="el => setGroup('关联产品', el)" class="group">
              <ProductBindings :certificate-id="detail.certificateId" :row-version="detail.rowVersion"
                :products="data.products" :editable="editable" @saved="emit('saved')" />
              <div v-if="!data.products.length" class="subtitle">关联产品　—</div>
            </div>
            <slot v-if="same(archive.version.id, detail.versionId) && same(snapshot.id, detail.snapshotId)" name="supplement"></slot>
          </div>
          <el-card shadow="never" class="aside">
            <template #header>
              <div class="flex justify-between items-center">
                <strong>{{ pending ? '待生效材料' : historical ? '当时适用材料' : '当前适用材料' }}</strong>
                <el-button link type="primary" @click="goToFiles('')">查看全部</el-button>
              </div>
            </template>
            <el-alert v-for="(notice, n) in view.notices" :key="n" type="warning" :title="notice" :closable="false" />
            <MaterialRows :rows="view.current" compact v-bind="rowProps"
              @preview="emit('preview', $event, view.current)" @download="download" />
            <el-empty v-if="!view.current.length" description="未返回适用材料" />
          </el-card>
        </div>
      </el-tab-pane>
      <el-tab-pane label="证件与附件" name="files">
        <MaterialPanel :archive="archive" :snapshot="snapshot" :view="view" :facts="data.facts" :focus="focus"
          :historical="historical" v-bind="rowProps" @focus="goToFiles" @clear="goToFiles('')" @select="select"
          @preview="preview" @download="download" @merge="merge"
          @reset-preview="emit('resetPreview')" />
        <slot name="access" :requested-id="requestedId" :version-id="archive.version.id"></slot>
      </el-tab-pane>
      <el-tab-pane :label="data.type === 'FDA' ? '变更记录' : '变更与延续记录'" name="changes">
        <RegistrationRecords :records="records" :certificate-id="detail.certificateId" :active="tab === 'changes'"
          v-bind="rowProps" @select="select" @focus="goToFiles"
          @approval="openApproval" @preview="preview" @download="download" />
        <slot v-if="!historical && !pending" name="confirmations"></slot>
      </el-tab-pane>
      <el-tab-pane label="审批记录" name="approvals">
        <el-button v-if="approvalId" type="primary" link @click="approvalId = undefined">返回全部审批记录</el-button>
        <EvidencePanel v-if="approvalEvidence.applications.length" :certificate-id="detail.certificateId"
          :version-id="archive.version.id" :archive="approvalEvidence" :authorized-file-ids="authorized"
          :can-download="canDownload" :downloading-file-id="busy" @download="download"
          @preview="approvalPreview" />
        <el-empty v-else description="未记录对应审批" />
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, shallowRef, watch } from 'vue'
import type { DccRegistrationCertificateDetailVO as Detail } from '@/api/dcc/registrationCertificate'
import { getRegistrationArchive, type FileSource, type Id, type RegistrationArchive } from '@/api/dcc/registrationCertificate/archive'
import { formatRegistrationCertificateDate as date } from '../shared/state'
import { formatRegistrationCertificateDateTime as dateTime } from '../shared/dateTimeDisplay'
import { appData, beforeActivation, materialView, same, snapshotFor, type Material } from './materials'
import { buildFields } from './fields'
import { buildRecords } from './records'
import ProductBindings from '../components/ProductBindings.vue'
import MaterialRows from './MaterialRows.vue'
import MaterialPanel from './MaterialPanel.vue'
import RegistrationRecords from './RegistrationRecords.vue'
import EvidencePanel from '../history/EvidencePanel.vue'

const props = defineProps<{
  detail: Detail; historicalRecord: boolean; activeTab: string; authorized: Set<string>
  requestedId?: Id; canDownload: boolean; busy: string
}>()
const emit = defineEmits<{
  'update:activeTab': [string]; saved: []; current: []; download: [Id, FileSource?]
  preview: [Material, Material[]]; merge: [Id, Id, boolean]; resetPreview: []
  archive: [Material[], number, number]; loadError: [string]
}>()
const message = useMessage()
const tab = computed({
  get: () => props.activeTab === 'renewals' ? 'changes' : props.activeTab,
  set: value => emit('update:activeTab', value)
})
const archives = shallowRef<RegistrationArchive[]>([])
const loading = ref(false)
const error = ref('')
const relatedError = ref('')
const focus = ref('')
const approvalId = ref<Id>()
const keyword = ref('')
const location = ref('')
const groupElements = new Map<string, HTMLElement>()
const setGroup = (title: string, component: any) => {
  if (component) groupElements.set(title, component.$el ?? component)
  else groupElements.delete(title)
}
const locate = (title: string) => groupElements.get(title)?.scrollIntoView({ behavior: 'smooth', block: 'start' })
const rowProps = computed(() => ({ authorized: props.authorized, busy: props.busy }))
const versionId = ref(props.detail.versionId)
const snapshotId = ref(props.detail.snapshotId)
const archive = computed(() => archives.value.find(a => same(a.version.id, versionId.value)))
const snapshot = computed(() => archive.value && snapshotFor(archive.value, snapshotId.value))
const current = computed(() => archives.value.find(a => a.version.status === 'CURRENT'))
const historical = computed(() => archive.value?.version.status === 'OLD' ||
  (props.historicalRecord && same(versionId.value, props.detail.versionId)) ||
  !same(archive.value?.snapshotId, snapshotId.value))
const pending = computed(() => !!archive.value && !!snapshot.value && beforeActivation(archive.value, snapshot.value))
const data = computed(() => archive.value && snapshot.value
  ? buildFields(props.detail, archive.value, snapshot.value, historical.value) : undefined)
const view = computed(() => archive.value && snapshot.value
  ? materialView(archives.value, archive.value, snapshot.value, historical.value) : undefined)
const editable = computed(() => !historical.value && !pending.value && same(versionId.value, props.detail.versionId)
  && props.detail.status === 'CURRENT' && !props.detail.hasPendingChange && !props.detail.hasPendingRenewal
  && data.value?.facts.ownProduct === true)
const statusType = computed(() => historical.value ? 'info' : pending.value ? 'warning'
  : ['暂停', '撤销', '已过期'].includes(data.value?.status ?? '') ? 'danger' : 'success')
const records = computed(() => {
  if (!view.value || !archive.value || !snapshot.value) return []
  if (!historical.value) return buildRecords(view.value, archives.value)
  const a = archive.value
  const revision = snapshot.value.revisionNo
  return buildRecords(view.value, [{ ...a, modifications: a.modifications.filter(m =>
    snapshotFor(a, m.snapshotId).revisionNo <= revision) }], snapshot.value.id)
})
const selectionKey = computed(() => [versionId.value, snapshotId.value].join('/'))
const options = computed(() => archives.value.flatMap(a => a.snapshots.map(s => {
  const event = a.changes.find(c => same(c.resultingSnapshotId, s.id) && !same(c.sourceSnapshotId, s.id))
  const item = a.modifications.find(m => same(m.snapshotId, s.id))
  const state = !same(s.id, a.snapshotId) ? '历史快照' : a.version.status === 'OLD' ? '旧证'
    : a.version.status === 'PENDING_EFFECTIVE' ? '待生效' : '当前'
  const action = event ? event.historicalSupplement ? '历史补录' : '变更'
    : item ? item.eventType === 'PRODUCT_BINDING_ADD' ? '追加产品' : '普通修改'
      : s.historicalImport ? '导入记录' : a.version.versionType === 'RENEWAL_CERTIFICATE' ? '延续' : '新建'
  return { key: [a.version.id, s.id].join('/'), label: [state, action, dateTime(s.recordedAt, '未记录时间')].join(' · '),
    versionId: a.version.id, snapshotId: s.id }
})))
const matches = (value: string) => value.toLowerCase().includes(keyword.value.trim().toLowerCase())
const showSummary = computed(() => {
  const d = data.value
  return !!d && matches(['顶部摘要', '产品名称', d.title, d.subtitle, '证件状态', d.status, d.type === 'DOMESTIC' ? '国内' : d.type,
    d.exempt ? '' : d.numberLabel, d.number, ...(d.type === 'CE' ? ['首次批准日期', date(d.facts.firstObtainedDate)] : []),
    ...d.primary.flatMap(f => [f.label, f.text])].join(' '))
})
const matching = computed(() => (data.value?.groups ?? []).map(g => ({
  title: g.title, fields: g.fields.filter(f => matches(g.title) || matches(f.label) || matches(f.text))
})).filter(g => g.fields.length))
const showRecords = computed(() => data.value?.type === 'CE' &&
  (archive.value?.version.versionType !== 'RENEWAL_CERTIFICATE' || data.value.revisionRows.length > 0) &&
  matches('CE 证书记录 证书编号 Rev. 签发日期 ' + data.value.revisionRows.map(r =>
    [r.revision, r.certificateNo, date(r.issueDate)].join(' ')).join(' ')))
const showProducts = computed(() => data.value?.facts.ownProduct &&
  matches('关联产品 DCC产品编码 ' + data.value.products.map(p => p.productCode + p.productName).join(' ')))
const locations = computed(() => [
  ...(showSummary.value ? ['顶部摘要'] : []), ...matching.value.map(g => g.title),
  ...(showRecords.value ? ['CE 证书记录'] : []), ...(showProducts.value ? ['关联产品'] : [])
])
watch(keyword, () => { location.value = '' })
const approvalEvidence = computed(() => {
  const all = view.value?.all ?? []
  const visible = (historical.value || pending.value) && archive.value ? [archive.value] : archives.value
  const historyIds = new Set(records.value.map(r => String(r.request?.id)))
  for (const g of view.value?.groups ?? []) if (g.entry.request) historyIds.add(String(g.entry.request.id))
  const applications = visible.flatMap(a => a.applications)
    .filter(app => !historical.value || historyIds.has(String(app.id)))
    .filter(app => !approvalId.value || same(approvalId.value, app.id))
    .map(app => {
      const detail = appData(app)
      const label = detail.historicalApprovalDateSupplement ? '历史补录'
        : ({ MODIFY_CERTIFICATE_ATTRIBUTES: '普通修改', CHANGE_CERTIFICATE: '变更',
          RENEWAL_CERTIFICATE: '延续', UPLOAD_CERTIFICATE: '新建' } as Record<string, string>)[detail.operation]
      return { ...app, operationLabel: label || '注册证申请', files: app.files.map(file =>
        ({ ...file, materialLabel: all.find(f => same(f.id, file.id))?.label })) }
    }).sort((a, b) => dateTime(b.requestedAt, '').localeCompare(dateTime(a.requestedAt, '')))
  return { applications, files: all.map(({ id, fileKind, originalName }) => ({ id, fileKind, originalName })), snapshots: [] }
})

const copyNumber = async () => {
  try {
    await navigator.clipboard.writeText(data.value!.number)
    message.success('编号已复制')
  } catch (e) {
    message.error('浏览器未允许复制，请选中编号手动复制。')
  }
}
const preview = (row: Material, rows: Material[]) => emit('preview', row, rows)
const download = (id: Id) => {
  const file = view.value?.all.find(f => same(f.id, id))
  if (!file) { message.error('此文件不属于当前可查看的材料。'); return }
  const source = file.source
  const pinned = historical.value || !file.applicable || source.archive.version.status === 'OLD' ||
    focus.value || tab.value === 'changes' || tab.value === 'approvals'
  if (pinned && source.operation !== 'support') {
    emit('download', file.id, { certificateId: props.detail.certificateId, versionId: source.archive.version.id,
      sourceSnapshotId: source.snapshot.id })
  } else emit('download', file.id)
}
const approvalPreview = (id: Id) => {
  const list = view.value?.all ?? []
  const row = list.find(f => same(id, f.id))
  if (row) preview(row, [row])
  else message.error('此文件不属于当前可查看的材料。')
}
const merge = (version: Id, snapshot: Id, history: boolean) => emit('merge', version, snapshot, history)
const reset = () => {
  keyword.value = ''
  location.value = ''
  focus.value = ''
  approvalId.value = undefined
  emit('resetPreview')
}
const publish = () => {
  if (!view.value) return
  emit('archive', view.value.all, approvalEvidence.value.applications.length, options.value.length)
}
const select = (version: Id, id: Id) => {
  const target = archives.value.find(a => same(a.version.id, version))
  if (!target) { message.error('该版本不可访问。'); return }
  if (target.version.status === 'CURRENT' && same(id, target.snapshotId) && !same(version, props.detail.versionId)) {
    emit('current')
    return
  }
  reset()
  versionId.value = version
  snapshotId.value = id
  tab.value = 'basic'
  publish()
}
const switchSnapshot = (key: string) => {
  const target = options.value.find(o => o.key === key)
  if (target) select(target.versionId, target.snapshotId)
}
const returnCurrent = () => {
  if (current.value) select(current.value.version.id, current.value.snapshotId)
}
const goToFiles = (key: string) => {
  emit('resetPreview')
  focus.value = key
  tab.value = 'files'
}
const openApproval = (id: Id) => {
  approvalId.value = id
  tab.value = 'approvals'
}
watch(tab, (value) => {
  emit('resetPreview')
  if (value !== 'files') focus.value = ''
  if (value !== 'approvals') approvalId.value = undefined
})
let sequence = 0
const load = async () => {
  const run = ++sequence
  loading.value = true
  error.value = relatedError.value = ''
  archives.value = []
  reset()
  try {
    const result = await getRegistrationArchive(props.detail.certificateId, props.detail.versionId)
    if (run !== sequence) return
    if (!same(result.version.id, props.detail.versionId) || !same(result.snapshotId, props.detail.snapshotId) ||
        result.version.status !== props.detail.status) throw new Error('读取期间证件已变动，请刷新详情。')
    const others = await Promise.allSettled(result.relatedVersionIds.map(async id => {
      const other = await getRegistrationArchive(props.detail.certificateId, id)
      if (!same(other.version.id, id)) throw new Error('关联版本响应不一致')
      return other
    }))
    if (run !== sequence) return
    const loaded = [result]
    for (const other of others) {
      if (other.status === 'fulfilled') loaded.push(other.value)
      else relatedError.value += '关联版本未能读取，相关材料未展示。' + (other.reason?.message || String(other.reason))
    }
    archives.value = loaded
    publish()
  } catch (e) {
    if (run !== sequence) return
    error.value = e instanceof Error ? e.message : String(e)
    archives.value = []
    emit('loadError', error.value)
  } finally {
    if (run === sequence) loading.value = false
  }
}
onMounted(load)
onBeforeUnmount(() => { sequence++ })
</script>

<style scoped>
.heading, .product, .number, .version-selection, .locator { display: flex; align-items: center; gap: 12px; }
.heading { justify-content: space-between; flex-wrap: wrap; margin-bottom: 18px; scroll-margin-top: 110px; }
.identity { flex: 1; min-width: min(380px, 100%); overflow-wrap: anywhere; }
.product { flex-wrap: wrap; }
.product h2 { font-size: 21px; line-height: 1.45; margin: 0; }
.subtitle, .number { margin-top: 6px; color: var(--el-text-color-regular); }
.number strong { white-space: pre-wrap; color: var(--el-text-color-primary); user-select: all; }
.version-selection { flex-wrap: wrap; max-width: 100%; }
.version-selection .el-select { width: min(360px, 100%); }
.columns { display: grid; grid-template-columns: minmax(0, 65fr) minmax(0, 35fr); gap: 16px; align-items: start; }
.locator { margin-bottom: 14px; }
.locator .el-select { width: 200px; }
.field-pane { min-width: 0; }
.group { margin-bottom: 14px; scroll-margin-top: 110px; }
.group :deep(.el-card__header), .aside :deep(.el-card__header) { padding: 13px 18px; }
dl { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 18px 28px; margin: 0; }
dl .wide { grid-column: 1 / -1; }
dt { margin-bottom: 6px; color: var(--el-text-color-secondary); font-size: 13px; }
dd { white-space: pre-wrap; margin: 0; overflow-wrap: anywhere; line-height: 1.7; }
a { color: var(--el-color-primary); }
.aside { position: sticky; top: 8px; max-height: calc(100vh - 138px); overflow-y: auto; }
@media (max-width: 960px) {
  .columns, dl { grid-template-columns: minmax(0, 1fr); }
  .aside { max-height: none; position: static; }
}
</style>
