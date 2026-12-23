<template>
  <el-skeleton v-if="loading" :rows="8" animated />
  <el-alert v-else-if="error" type="error" :title="error" :closable="false">
    <el-button link type="primary" @click="load">重新读取档案</el-button>
  </el-alert>
  <div
    v-else-if="archive && snapshot && data && view"
    class="app registration-detail-prototype"
    @keydown.esc="previewing && emit('resetPreview')"
  >
    <div id="head" :ref="el => setGroup('顶部摘要', el)" class="header">
      <div class="row between">
        <div class="grow">
          <h1>{{ data.title || '—' }}</h1>
          <template v-if="data.subtitle">{{ data.subtitle }}<br /></template>
          <div class="row">
            <span class="chip">{{ data.type === 'DOMESTIC' ? '国内 · NMPA' : data.type }}</span>
            <template v-if="!data.exempt">
              <span class="mono">{{ data.numberLabel }}：{{ data.number || '—' }}</span>
              <button v-if="data.number" class="link" @click="copy(data.number)">复制</button>
            </template>
            <span class="chip" :class="statusClass">{{ historical ? '留档状态：' : '' }}{{ data.status }}</span>
            <button v-if="numberFiles.length && tab === 'basic'" class="link" @click="preview(numberFiles[0], numberFiles)">
              关联材料（{{ numberFiles.length }}）
            </button>
          </div>
        </div>
        <div class="headright">
          <select :value="selectionKey" aria-label="查看历史快照" @change="switchSnapshot(($event.target as HTMLSelectElement).value)">
            <option v-for="o in options" :key="o.key" :value="o.key">{{ o.label }}</option>
          </select>
          <div v-if="(historical || pending) && current" class="return">
            <button class="primary" @click="returnCurrent">返回当前详情</button>
          </div>
        </div>
      </div>
      <slot name="summary" :certificate-facts="data.facts" :primary="data.primary"></slot>
    </div>
    <div id="tabs" class="tabs" role="tablist" data-testid="registration-certificate-detail-tabs">
      <button role="tab" data-tab="basic" :aria-selected="tab === 'basic'" :class="{ on: tab === 'basic' }" @click="tab = 'basic'">证件详情</button>
      <button v-if="showFileTab" role="tab" data-tab="files" :aria-selected="tab === 'files'" :class="{ on: tab === 'files' }" @click="tab = 'files'">证件与附件（{{ view.current.length }}）</button>
      <button role="tab" data-tab="changes" :aria-selected="tab === 'changes'" :class="{ on: tab === 'changes' }" @click="tab = 'changes'">{{ filing || data.type === 'FDA' ? '变更记录' : '变更与延续记录' }}</button>
      <button role="tab" data-tab="approvals" :aria-selected="tab === 'approvals'" :class="{ on: tab === 'approvals' }" @click="tab = 'approvals'">审批记录</button>
    </div>
    <main id="main" class="main">
      <div v-if="relatedError" class="banner" role="alert">{{ relatedError }}</div>
      <div v-if="historical" class="banner">正在查看 {{ dateTime(snapshot.recordedAt, '未记录建档时点') }} {{ pending ? '生效前快照' : '历史留档' }}。此处字段及当时关联材料不作为当前有效性依据。</div>
      <div v-else-if="pending" class="banner">该版本尚未生效，当前证件及适用批件保持原状。</div>
      <div v-if="data.unrecordedProjects" class="banner">该快照记录了项目关联，但未保存当时的项目代码文本。</div>
      <div
        ref="work" class="work" role="tabpanel"
        :class="{ single: (tab !== 'basic' || !showSidePanel) && !previewing, preview: previewing && !expanded, enlarge: previewing && expanded,
                  'show-materials': showMaterials && tab === 'basic' && !previewing }"
      >
        <div class="left" :hidden="tab !== 'basic'">
          <div class="navbox">
            <div class="search">
              <input id="q" v-model="keyword" placeholder="搜索字段名称或内容…" aria-label="搜索字段名或内容" />
              <button @click="keyword = ''">清除</button>
              <button v-if="showSidePanel" class="mobile-toggle" @click="showMaterials = true">材料（{{ view.current.length }}）</button>
            </div>
            <div class="nav" role="navigation" aria-label="定位分组">
              <button v-for="name in navigation" :key="name" :class="{ on: location === name }" @click="jump(name)">{{ name }}</button>
            </div>
          </div>
          <div id="leftscroll" ref="fieldScroll" class="scroll">
            <div v-if="!locations.length" class="empty">未找到匹配字段。</div>
            <section v-for="g in matching" :key="g.title" :ref="el => setGroup(g.title, el)" class="panel">
              <div class="panelhead"><strong>{{ g.title }}</strong></div>
              <div v-if="g.title === '证书 Rev. 记录'" class="tablewrap">
                <table>
                  <thead><tr><th>Rev.</th><th>证书编号</th><th>签发日期</th></tr></thead>
                  <tbody>
                    <tr v-for="(row, i) in data.revisionRows" :key="i">
                      <td>{{ row.revision || '—' }}</td><td>{{ row.certificateNo || '—' }}</td><td>{{ date(row.issueDate) }}</td>
                    </tr>
                  </tbody>
                </table>
              </div>
              <div v-else class="fields">
                <div
                  v-for="field in g.fields" :key="field.key" class="field" :data-field="field.key"
                  :class="{ wide: g.title === '顶部信息匹配' || wideField(field), highlight: previewing && activeField === field.key }"
                >
                  <div class="label">{{ field.label }}</div>
                  <div class="fieldval" :class="{ emptyval: field.text === '—' }">
                    <a v-if="field.link" :href="field.link" target="_blank" rel="noopener noreferrer">查看官方记录</a>
                    <template v-else>{{ field.text }}</template>
                    <button v-if="canCopy(field)" class="link copy" @click="copy(field.text)">复制</button>
                    <div v-if="fieldFiles[field.key]?.length" class="fileops">
                      <button class="link" @click="showRelated(field.key)">关联材料（{{ fieldFiles[field.key].length }}）</button>
                      <button class="link" @click="previewField(field.key)">查看原件</button>
                    </div>
                  </div>
                </div>
              </div>
              <div v-if="g.title === '产品归属与关联' && showProducts" class="system-control">
                <ProductBindings
:certificate-id="detail.certificateId" :row-version="detail.rowVersion"
                  :products="data.products" :editable="editable" @saved="emit('saved')" />
                <div v-if="!data.products.length" class="pad muted">关联产品　—</div>
              </div>
            </section>
            <slot v-if="same(archive.version.id, detail.versionId) && same(snapshot.id, detail.snapshotId)" name="supplement"></slot>
          </div>
        </div>
        <div v-if="showFileTab" class="left" :hidden="tab !== 'files'">
          <MaterialPanel
:request-picker="requestPicker"
            :archive="archive" :source-available="sourceAvailable" :snapshot="snapshot" :view="view" :facts="data.facts" :focus="focus"
            :historical="historical" v-bind="rowProps" @focus="goToFiles" @clear="goToFiles('')" @select="select"
            @preview="preview" @download="download" @merge="merge" @reset-preview="emit('resetPreview')"
          >
            <template #access><slot name="access" :selected-files="selectedFiles" :archives="archives" :requested-id="requestedId" :version-id="archive.version.id"></slot></template>
          </MaterialPanel>
        </div>
        <div class="left" :hidden="tab !== 'changes'">
          <div class="scroll">
            <RegistrationRecords
:records="records" :filing="filing" :fda="data.type === 'FDA'" :certificate-id="detail.certificateId" :active="tab === 'changes'"
              v-bind="rowProps" @select="select" @focus="goToFiles"
              @approval="openApproval" @preview="preview" @download="download" />
            <slot v-if="!historical && !pending" name="confirmations"></slot>
          </div>
        </div>
        <div class="left" :hidden="tab !== 'approvals'">
          <div class="scroll">
            <button v-if="approvalId" class="link" @click="approvalId = undefined">返回全部审批记录</button>
            <EvidencePanel
              v-if="approvalEvidence.applications.length" class="applications" :certificate-id="detail.certificateId"
              :version-id="archive.version.id" :archive="approvalEvidence" :authorized-file-ids="authorized"
              :can-download="canDownload" :downloading-file-id="busy" @download="download" @preview="approvalPreview"
            />
            <div v-else class="note">未记录对应审批</div>
            <ArchiveSnapshots
              :archives="archives" :active-version="archive.version.id" :active-snapshot="snapshot.id"
              :historical="historical || pending" :detail="detail" :options="options" @select="select"
            />
          </div>
        </div>
        <aside v-if="showSidePanel || previewing" class="right" :hidden="tab !== 'basic' && !previewing">
          <slot v-if="previewing" name="preview" :download="download"></slot>
          <div id="rightscroll" ref="materialScroll" class="scroll" :hidden="previewing" aria-label="适用材料">
            <section class="panel">
              <div class="panelhead">
                <strong>{{ relatedKey ? '关联材料' : pending ? '待生效材料' : historical ? '当时适用材料' : '当前适用材料' }}</strong>
                <button class="mobile-toggle" @click="showMaterials = false">返回字段</button>
                <button v-if="relatedKey" class="link" @click="showRelated('')">返回全部材料</button>
                <button v-else class="link" @click="goToFiles('')">查看全部材料 ›</button>
              </div>
              <div v-for="(notice, n) in view.notices" :key="n" class="note warning" role="alert">{{ notice }}</div>
              <MaterialRows
v-if="relatedKey" :rows="fieldFiles[relatedKey]" compact v-bind="rowProps"
                @preview="preview($event, fieldFiles[relatedKey])" @download="download" />
              <MaterialRows
v-else :rows="view.current" compact v-bind="rowProps"
                @preview="emit('preview', $event, view.current)" @download="download" />
              <div v-if="!view.current.length" class="empty">未返回适用材料</div>
            </section>
          </div>
        </aside>
      </div>
    </main>
  </div>
</template>

<script setup lang="ts">
import type { RequestPicker } from '../download/types'
import { computed, nextTick, onBeforeUnmount, onMounted, ref, shallowRef, watch } from 'vue'
import type { DccRegistrationCertificateDetailVO as Detail } from '@/api/dcc/registrationCertificate'
import { getRegistrationArchive, type FileSource, type Id, type RegistrationArchive } from '@/api/dcc/registrationCertificate/archive'
import { formatRegistrationCertificateDate as date } from '../shared/state'
import { formatRegistrationCertificateDateTime as dateTime } from '../shared/dateTimeDisplay'
import { isFiling } from '../shared/facts'
import { appData, beforeActivation, materialView, same, snapshotFor, type Material } from './materials'
import { buildFields, type Field } from './fields'
import { fieldMaterials } from './fieldMaterials'
import ArchiveSnapshots from './ArchiveSnapshots.vue'
import { buildRecords } from './records'
import ProductBindings from '../components/ProductBindings.vue'
import MaterialRows from './MaterialRows.vue'
import MaterialPanel from './MaterialPanel.vue'
import RegistrationRecords from './RegistrationRecords.vue'
import EvidencePanel from '../history/EvidencePanel.vue'

const props = defineProps<{
  detail: Detail; historicalRecord: boolean; activeTab: string; authorized: Set<string>
  previewing?: boolean; expanded?: boolean; requestedId?: Id; requestPicker?: RequestPicker; canDownload: boolean; busy: string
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
const fieldScroll = ref<HTMLElement>()
const materialScroll = ref<HTMLElement>()
const showMaterials = ref(false)
const activeField = ref('')
const relatedKey = ref('')
const locate = (title: string) => {
  location.value = title
  const el = groupElements.get(title)
  const pane = fieldScroll.value
  if (!pane || !el) return
  pane.scrollTo({ top: pane.scrollTop + el.getBoundingClientRect().top - pane.getBoundingClientRect().top, behavior: 'smooth' })
}
const wideField = (field: Field) => field.text.length > 35 || field.text.includes('\n') ||
  ['modelSpecification', 'modelSpecifications', 'registrantName', 'structureComposition', 'intendedUse', 'technicalRequirements', 'productionAddress', 'changeDescription',
    'otherContentDescription', 'remark', 'residenceAddress', 'entrustedEnterpriseName'].includes(field.key)
const rowProps = computed(() => ({ authorized: props.authorized, busy: props.busy }))
const versionId = ref(props.detail.versionId)
const snapshotId = ref(props.detail.snapshotId)
const archive = computed(() => archives.value.find(a => same(a.version.id, versionId.value)))
const snapshot = computed(() => archive.value && snapshotFor(archive.value, snapshotId.value))
const sourceAvailable = computed(() => !archive.value?.renewal || archives.value.some(a =>
  same(a.version.id, archive.value?.renewal?.sourceVersionId)))
const current = computed(() => archives.value.find(a => a.version.status === 'CURRENT'))
const historical = computed(() => archive.value?.version.status === 'OLD' ||
  (props.historicalRecord && same(versionId.value, props.detail.versionId)) ||
  !same(archive.value?.snapshotId, snapshotId.value))
const pending = computed(() => !!archive.value && !!snapshot.value && beforeActivation(archive.value, snapshot.value))
const data = computed(() => archive.value && snapshot.value
  ? buildFields(props.detail, archive.value, snapshot.value, historical.value) : undefined)
const view = computed(() => archive.value && snapshot.value
  ? materialView(archives.value, archive.value, snapshot.value, historical.value) : undefined)
const linkedFiles = computed(() => archive.value && snapshot.value && data.value && view.value
  ? fieldMaterials(archive.value, snapshot.value, data.value, view.value.current) : undefined)
const filing = computed(() => isFiling(data.value?.facts))
const showFileTab = computed(() => !filing.value || !!view.value?.all.length)
const showSidePanel = computed(() => !filing.value || !!view.value?.current.length)
const fieldFiles = computed<Record<string, Material[]>>(() => linkedFiles.value?.fields ?? {})
const numberFiles = computed(() => linkedFiles.value?.number ?? [])
const showRelated = (key: string) => {
  emit('resetPreview')
  relatedKey.value = key
  showMaterials.value = true
  if (materialScroll.value) materialScroll.value.scrollTop = 0
}
const previewField = (key: string) => {
  const rows = fieldFiles.value[key]
  if (!rows?.length) return
  activeField.value = key
  preview(rows[0], rows)
}
const editable = computed(() => !historical.value && !pending.value && same(versionId.value, props.detail.versionId)
  && props.detail.status === 'CURRENT' && !props.detail.hasPendingChange && !props.detail.hasPendingRenewal
  && data.value?.facts.ownProduct === true)
const statusClass = computed(() => historical.value ? '' : pending.value ? 'warn'
  : ['暂停', '撤销', '已过期'].includes(data.value?.status ?? '') ? 'bad' : 'good')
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
  return { key: [a.version.id, s.id].join('/'), action, label: [state, action, dateTime(s.recordedAt, '未记录时间')].join(' · '),
    versionId: a.version.id, snapshotId: s.id }
})))
const matches = (value: string) => value.toLowerCase().includes(keyword.value.trim().toLowerCase())
const canCopy = (item: Field) => item.text !== '—' &&
  ['projectCode', 'productCode', 'regulationCode', 'listingNumber', 'certificateHolder'].includes(item.key)
const sections = computed(() => {
  const info = data.value
  if (!info) return []
  // Preserve all eight forms' fields, using the prototype's section order.
  const fields = info.groups.flatMap(g => g.fields)
  const groups: Array<{title: string; fields: Field[]}> = []
  const add = (title: string, ...keys: string[]) => {
    const items = keys.map(key => fields.find(f => f.key === key)).filter((f): f is Field => !!f)
    if (items.length) groups.push({ title, fields: items })
  }
  if (isFiling(info.facts)) {
    add('生产信息', 'entrustedEnterpriseName')
  } else if (info.type === 'FDA') {
    add('FDA 审批信息', 'regulationCode', 'registrationLink', 'approvalLetterStatus')
    add('产品信息', 'tradeName')
    add('持证信息', 'certificateHolder', 'customerName')
  } else {
    const ce = info.type === 'CE'
    if (ce) add('证书信息', 'approvalDate', 'certificateHolder', 'registrationLink', 'firstObtainedDate')
    else add('证件信息', 'firstObtainedDate', 'registrationLink', 'certificateHolder', 'approvalDate')
    if (ce && info.revisionRows.length) groups.push({ title: '证书 Rev. 记录', fields: [] })
    add('产品信息', 'tradeName', 'modelSpecifications', 'modelSpecification',
      ...(ce ? ['intendedUse', 'structureComposition'] : ['structureComposition', 'intendedUse']), 'technicalRequirements')
    add('主体与生产信息', 'registrantName', 'residenceAddress', 'selfProduction', 'productionAddress', 'entrustedEnterpriseName')
  }
  add('产品归属与关联', 'ownProduct', 'ownerCompanyName', 'projectCode')
  add('补充说明', 'changeDescription', 'otherContentDescription', 'remark')
  add('建档信息', 'uploader', 'uploadedAt', 'approver', 'formalizedAt')
  return groups
})
const showProducts = computed(() => !!data.value?.facts.ownProduct && (!filing.value || data.value.products.length > 0) &&
  matches('产品归属与关联 关联产品 DCC产品编码 ' + data.value.products.map(p => p.productCode + p.productName).join(' ')))
const matching = computed(() => {
  const info = data.value
  if (!info || !keyword.value.trim()) return sections.value
  const hits = (fields: Field[]) => fields.filter(f => matches(f.label) || matches(f.text))
  const top = hits([
    { key: 'title', label: '产品名称', text: [info.title, info.subtitle].filter(Boolean).join(' / ') },
    ...(!info.exempt ? [{ key: 'number', label: info.numberLabel, text: info.number || '—' }] : []),
    { key: 'status', label: '证件状态', text: info.status },
    { key: 'type', label: '注册证类型', text: info.type === 'DOMESTIC' ? '国内 · NMPA' : info.type },
    ...(info.type === 'CE' && info.facts.firstObtainedDate
      ? [{ key: 'firstObtainedDate', label: '首次批准日期', text: date(info.facts.firstObtainedDate) }] : []),
    ...info.primary
  ])
  const groups = sections.value.map(g => ({ title: g.title, fields: matches(g.title) ? g.fields : hits(g.fields) }))
    .filter(g => g.fields.length || (g.title === '产品归属与关联' && showProducts.value) ||
      (g.title === '证书 Rev. 记录' && matches('证书 Rev. 记录 证书编号 签发日期 ' + info.revisionRows.map(r =>
        [r.revision, r.certificateNo, date(r.issueDate)].join(' ')).join(' '))))
  if (top.length) groups.unshift({ title: '顶部信息匹配', fields: top })
  return groups
})
const navigation = computed(() => sections.value.map(g => g.title))
const locations = computed(() => matching.value.map(g => g.title))
const jump = async (title: string) => {
  if (keyword.value) {
    keyword.value = ''
    await nextTick()
  }
  locate(title)
}
watch(keyword, () => {
  location.value = ''
  if (fieldScroll.value) fieldScroll.value.scrollTop = 0
})
// A change of column width can reflow long fields. Restore the original scroll offsets after the grid settles.
const work = ref<HTMLElement>()
let tabOffset: { pane: HTMLElement; top: number; left: number } | undefined
let offsets = [0, 0]
watch(() => props.previewing, (open) => {
  if (open) {
    const pane = work.value?.querySelector?.<HTMLElement>('.left:not([hidden]) > .scroll')
    tabOffset = pane && pane !== fieldScroll.value ? { pane, top: pane.scrollTop, left: pane.scrollLeft } : undefined
    offsets = [fieldScroll.value?.scrollTop ?? 0, materialScroll.value?.scrollTop ?? 0]
  } else {
    activeField.value = ''
    void nextTick(() => {
      if (tabOffset) {
        tabOffset.pane.scrollTop = tabOffset.top
        tabOffset.pane.scrollLeft = tabOffset.left
        tabOffset = undefined
      }
      if (fieldScroll.value) fieldScroll.value.scrollTop = offsets[0]
      if (materialScroll.value) materialScroll.value.scrollTop = offsets[1]
    })
  }
})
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

const copy = async (value: string) => {
  try {
    await navigator.clipboard.writeText(value)
    message.success('已复制')
  } catch (e) {
    message.error('浏览器未允许复制，请选中内容手动复制。')
  }
}
const preview = (row: Material, rows: Material[]) => emit('preview', row, rows)
const downloadTarget = (file: Material): { id: Id; versionId: Id; source?: FileSource } => {
  const source = file.source
  if (file.accessVersionId != null && file.sourceSnapshotId != null) {
    return { id: file.id, versionId: file.accessVersionId, source: { certificateId: props.detail.certificateId,
      versionId: file.accessVersionId, sourceSnapshotId: file.sourceSnapshotId } }
  }
  const pinned = historical.value || !file.applicable || source.archive.version.status === 'OLD' ||
    focus.value || tab.value === 'changes' || tab.value === 'approvals'
  if (pinned && source.operation !== 'support') {
    return { id: file.id, versionId: source.archive.version.id, source: { certificateId: props.detail.certificateId, versionId: source.archive.version.id,
      sourceSnapshotId: source.snapshot.id } }
  }
  return { id: file.id, versionId: source.archive.version.id }
}
const selectedFiles = (ids: string[]) => {
  const files = new Map(view.value?.all.map(file => [String(file.id), file]))
  return ids.map(id => {
    const file = files.get(id)
    if (!file) throw new Error('所选材料已变更，请刷新后重新选择。')
    return downloadTarget(file)
  })
}
const download = (id: Id) => {
  const file = view.value?.all.find(f => same(f.id, id))
  if (!file) { message.error('此文件不属于当前可查看的材料。'); return }
  const target = downloadTarget(file)
  emit('download', target.id, target.source)
}
const approvalPreview = (id: Id) => {
  const list = view.value?.all ?? []
  const row = list.find(f => same(id, f.id))
  if (row) preview(row, [row])
  else message.error('此文件不属于当前可查看的材料。')
}
const merge = (version: Id, snapshot: Id, history: boolean) => emit('merge', version, snapshot, history)
const reset = () => {
  tabOffset = undefined
  offsets = [0, 0]
  activeField.value = relatedKey.value = ''
  showMaterials.value = false
  if (fieldScroll.value) fieldScroll.value.scrollTop = 0
  if (materialScroll.value) materialScroll.value.scrollTop = 0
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
  void nextTick(() => {
    const pane = work.value?.querySelector?.<HTMLElement>('.material-scroll')
    if (pane) pane.scrollTop = 0
  })
}
const openApproval = (id: Id) => {
  approvalId.value = id
  tab.value = 'approvals'
}
watch(tab, (value) => {
  showMaterials.value = false
  relatedKey.value = ''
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

<style src="./registration-prototype.css"></style>
