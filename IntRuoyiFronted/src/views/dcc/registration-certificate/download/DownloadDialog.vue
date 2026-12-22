<template>
  <el-dialog
    :model-value="modelValue"
    :title="title"
    width="min(1120px, 96vw)"
    top="4vh"
    append-to-body
    destroy-on-close
    :show-close="false"
    :close-on-click-modal="false"
    :close-on-press-escape="!submitting"
    style="--el-dialog-padding-primary: 0px; --el-dialog-border-radius: 10px"
    @update:model-value="close"
  >
    <template #header="{ titleId }">
      <header class="application">
        <h1 :id="titleId">{{ title }}</h1>
        <div class="steps">
          <template v-for="(text, index) in ['选择文件', '填写用途', '提交完成']" :key="text">
            <i v-if="index"></i>
            <b v-if="step === index" aria-current="step">{{ index + 1 }}　{{ text }}</b>
            <span v-else>{{ index + 1 }}　{{ text }}</span>
          </template>
        </div>
        <button class="link close" aria-label="关闭" :disabled="submitting" @click="close">×</button>
      </header>
    </template>
    <main class="application" :aria-busy="loading || submitting">
      <div class="identity">
        <span class="badge">{{ certificateType === 'DOMESTIC' ? '国内' : certificateType }}</span>
        <strong>{{ productName }}</strong>
        <span class="id">{{ numberLabel }}　{{ certificateNo }}</span>
      </div>
      <div v-if="receipt" class="done" role="status">
        <div class="tick">✓</div>
        <h2>已提交 1 张申请单，共 {{ receipt.total }} 份文件</h2>
        <p>申请编号　{{ receipt.requestId }}　·　{{ receipt.status }}</p>
        <p>当前适用 {{ receipt.current }} 份　·　历史材料 {{ receipt.total - receipt.current }} 份</p>
        <p class="muted">整单通过后，仅本次申请的文件获得长期下载授权，可重复下载。驳回后可重新申请。</p>
        <button class="primary" @click="close">返回材料列表</button>
      </div>
      <template v-else>
        <div class="content">
          <p v-if="submissionError" class="error" role="alert">{{ submissionError }}</p>
          <p v-if="removed" class="error" role="alert">
            {{ removed }} 份材料已不可申请或不可见，请核对剩余选择后重新确认。
          </p>
          <div v-if="loading" class="empty" role="status">正在核对材料和下载授权…</div>
          <div v-else-if="error || awaitingRefresh" class="empty error" role="alert">
            {{ error || '材料状态需要重新核对。' }}
            <button class="link" @click="emit('refresh')">重新加载</button>
          </div>
          <template v-else>
            <h3 v-if="confirming">本次申请清单</h3>
            <div v-else class="tools">
              <div class="tabs">
                <button
                  v-for="tab in tabs"
                  :key="tab.name"
                  :class="{ active: filter === tab.name }"
                  :aria-pressed="filter === tab.name"
                  @click="filter = tab.name"
                >
                  {{ tab.name }} {{ tab.count }}
                </button>
              </div>
              <input
                v-model="query"
                type="search"
                class="search"
                aria-label="搜索材料"
                placeholder="搜索文件名、分类或日期"
              />
            </div>
            <div class="box" :key="step + filter + query">
              <table v-if="groups.length">
                <colgroup>
                  <col v-if="!confirming" style="width: 46px" />
                  <col style="width: 18%" />
                  <col />
                  <col style="width: 19%" />
                  <col style="width: 13%" />
                  <col style="width: 14%" />
                </colgroup>
                <thead>
                  <tr>
                    <th v-if="!confirming" class="check">选择</th>
                    <th>材料分类</th>
                    <th>文件名称</th>
                    <th>来源 / 业务日期</th>
                    <th>材料状态</th>
                    <th>{{ confirming ? '操作' : '下载申请' }}</th>
                  </tr>
                </thead>
                <tbody v-for="group in groups" :key="group.id">
                  <tr class="grp">
                    <td :colspan="confirming ? 5 : 6">
                      <div class="group">
                        <div>
                          <b>{{ group.name }}</b>
                          <small>{{ group.rows.length }} 份</small>
                        </div>
                        <div v-if="!confirming" class="row">
                          <button
                            v-if="group.trio.length"
                            class="link"
                            :disabled="group.trio.every(isPicked)"
                            @click="setPicked(group.trio, true)"
                          >
                            勾选当前 K 号三件套（{{ group.trio.length }} 份可申请）
                          </button>
                          <label>
                            <input
                              type="checkbox"
                              :disabled="!group.can.length"
                              :checked="group.all"
                              :indeterminate.prop="group.partial"
                              @change="setPicked(group.can, !group.all)"
                            />
                            全选可申请材料（{{ group.can.length }}）
                          </label>
                        </div>
                      </div>
                    </td>
                  </tr>
                  <tr
                    v-for="file in group.rows"
                    :key="file.id"
                    :data-business-file-id="file.id"
                    :class="{ pick: !confirming && eligible(file), checked: !confirming && isPicked(file) }"
                    @click="!confirming && toggle(file)"
                  >
                    <td v-if="!confirming" class="check">
                      <input
                        type="checkbox"
                        :checked="isPicked(file)"
                        :disabled="!eligible(file)"
                        :aria-label="group.name + ' ' + file.originalName"
                        @click.stop
                        @change="toggle(file)"
                      />
                    </td>
                    <td>{{ file.materialLabel }}</td>
                    <td>
                      <div class="file">
                        <RegistrationFileIcon :file-name="file.originalName" />
                        <span>{{ file.originalName }}</span>
                      </div>
                    </td>
                    <td>
                      {{ file.source }}
                      <small class="nowrap">{{ file.date }}</small>
                    </td>
                    <td>{{ file.materialStatus }}</td>
                    <td>
                      <button v-if="confirming" class="link" :disabled="submitting" @click.stop="toggle(file)">
                        移除
                      </button>
                      <template v-else>
                        <span class="tag" :class="file.status">{{ labels[file.status] }}</span>
                        <small v-if="file.reason" class="reason">{{ file.reason }}</small>
                        <details v-if="file.status === 'REJECTED' && file.rejectReason" @click.stop>
                          <summary>上次驳回原因</summary>
                          {{ file.rejectReason }}
                        </details>
                      </template>
                    </td>
                  </tr>
                </tbody>
              </table>
              <div v-else class="empty">
                没有符合条件的文件。
                <button v-if="filter !== '全部' || query" class="link" @click="showAll">查看全部</button>
              </div>
            </div>
            <template v-if="confirming">
              <h3>
                <label for="download-purpose">
                  <span class="error">*</span>
                  申请用途
                </label>
              </h3>
              <textarea
                id="download-purpose"
                v-model="purpose"
                maxlength="512"
                required
                :disabled="submitting"
                placeholder="请说明本次下载这些材料的用途，例如用于客户产品注册资料核对"
              ></textarea>
              <p class="hint">所有文件共用一个申请用途，整单审批。通过后逐份长期授权，可重复下载。</p>
            </template>
            <p v-else class="hint">当前适用材料和历史材料可一起申请。全选仅勾选本组筛选结果中可申请的文件。</p>
          </template>
        </div>
        <footer v-if="ready">
          <div class="row" aria-live="polite">
            <b>已选 {{ selected.length }} 份</b>
            <span class="muted">当前适用 {{ currentCount }} 份　历史材料 {{ selected.length - currentCount }} 份</span>
            <button v-if="!confirming && selected.length" class="link" @click="picked.clear()">清空选择</button>
          </div>
          <div class="row">
            <button v-if="confirming" :disabled="submitting" @click="confirming = false">返回修改</button>
            <button class="primary" :disabled="!canAdvance" @click="advance">
              {{ submitting ? '正在提交…' : confirming ? `提交下载申请（${selected.length} 份）` : '下一步，填写用途' }}
            </button>
          </div>
        </footer>
      </template>
    </main>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { Id } from '@/api/dcc/registrationCertificate/archive'
import type { CertificateType } from '../shared/facts'
import { resolveRegistrationCertificateUserMessage } from '../shared/state'
import RegistrationFileIcon from '../detail/RegistrationFileIcon.vue'
import type { DownloadFile, DownloadReceipt, DownloadSubmission } from './types'

const props = defineProps<{
  modelValue: boolean
  certificateId: Id
  certificateType: CertificateType
  certificateNo: string
  certificateNumberLabel?: string
  productName: string
  files: DownloadFile[]
  initialIds?: Id[]
  loading?: boolean
  error?: string
  submitRequest: (request: DownloadSubmission) => Promise<DownloadReceipt>
}>()
const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  refresh: []
  success: [result: DownloadReceipt]
}>()

const labels: Record<DownloadFile['status'], string> = {
  AVAILABLE: '可申请',
  AUTHORIZED: '已授权',
  PENDING: '审批中',
  REJECTED: '已驳回 · 可重申',
  WITHDRAWN: '已撤销 · 可重申',
  BLOCKED: '不可申请'
}
const eligible = (file: DownloadFile) =>
  file.status === 'AVAILABLE' || file.status === 'REJECTED' || file.status === 'WITHDRAWN'
const numberLabel = computed(
  () =>
    props.certificateNumberLabel ?? { DOMESTIC: '注册证号', CE: '证书编号', FDA: '当前 K 号' }[props.certificateType]
)
const query = ref('')
const filter = ref('全部')
const picked = ref(new Set<string>())
const isPicked = (file: DownloadFile) => picked.value.has(String(file.id))
const purpose = ref('')
const confirming = ref(false)
const submitting = ref(false)
const submissionError = ref('')
const awaitingRefresh = ref(false)
const removed = ref(0)
const receipt = ref<DownloadReceipt & { total: number; current: number }>()
const step = computed(() => (receipt.value ? 2 : confirming.value ? 1 : 0))
const title = computed(() => ['申请下载', '确认下载申请', '申请已提交'][step.value])
const ready = computed(() => props.modelValue && !props.loading && !props.error && !awaitingRefresh.value)
const rows = computed(() => {
  // 同一份沿用件可能也出现在历史清单中，只保留当前适用的一行。
  const unique = new Map<string, DownloadFile>()
  for (const file of props.files) {
    const id = String(file.id)
    if (!unique.has(id) || !file.historical) unique.set(id, file)
  }
  return Array.from(unique.values()).sort((a, b) => Number(a.historical) - Number(b.historical))
})
const selected = computed(() => rows.value.filter(isPicked))
const currentCount = computed(() => selected.value.filter((file) => !file.historical).length)
const tabs = computed(() => {
  const total = rows.value.length
  const history = rows.value.filter((file) => file.historical).length
  return [
    { name: '全部', count: total },
    { name: '当前适用', count: total - history },
    { name: '历史材料', count: history },
    { name: '已选', count: selected.value.length }
  ]
})
const groups = computed(() => {
  const visible = new Map<string, DownloadFile[]>()
  const needle = query.value.trim().toLowerCase()
  for (const file of confirming.value ? selected.value : rows.value) {
    if (!confirming.value) {
      if (filter.value === '当前适用' && file.historical) continue
      if (filter.value === '历史材料' && !file.historical) continue
      if (filter.value === '已选' && !isPicked(file)) continue
      const fields = [
        file.materialLabel,
        file.originalName,
        file.source,
        file.date,
        file.groupName,
        file.materialStatus
      ]
      if (!fields.join(' ').toLowerCase().includes(needle)) continue
    }
    if (!visible.has(file.groupId)) visible.set(file.groupId, [])
    visible.get(file.groupId)!.push(file)
  }
  return Array.from(visible, ([id, rows]) => {
    const can = rows.filter(eligible)
    const count = can.filter(isPicked).length
    const trio =
      props.certificateType === 'FDA' && !needle && filter.value !== '已选'
        ? can.filter((file) => !file.historical && file.currentFdaTrio)
        : []
    return {
      id,
      rows,
      name: rows[0].groupName,
      can,
      trio,
      all: count > 0 && count === can.length,
      partial: count > 0 && count < can.length
    }
  })
})

const showAll = () => {
  filter.value = '全部'
  query.value = ''
}
let generation = 0
watch(
  () => [props.modelValue, props.certificateId] as const,
  () => {
    generation++
    showAll()
    picked.value = new Set(props.initialIds?.map(String))
    purpose.value = ''
    receipt.value = undefined
    submissionError.value = ''
    removed.value = 0
    confirming.value = submitting.value = awaitingRefresh.value = false
  },
  { immediate: true }
)

watch(
  [rows, () => props.loading, () => props.error, () => props.modelValue, () => props.certificateId],
  () => {
    if (!props.modelValue || props.loading || props.error || receipt.value) return
    awaitingRefresh.value = false
    const valid = selected.value.filter(eligible)
    const unavailable = picked.value.size - valid.length
    if (unavailable > 0) {
      picked.value = new Set(valid.map((file) => String(file.id)))
      removed.value = unavailable
      confirming.value = false
      showAll()
    }
  },
  { immediate: true }
)
const setPicked = (files: DownloadFile[], on: boolean) => {
  if (!ready.value || submitting.value || receipt.value) return
  for (const file of files) {
    if (!eligible(file)) continue
    if (on) picked.value.add(String(file.id))
    else picked.value.delete(String(file.id))
  }
  if (confirming.value && !picked.value.size) {
    confirming.value = false
    showAll()
  }
}
const toggle = (file: DownloadFile) => setPicked([file], !isPicked(file))
const close = () => {
  if (!submitting.value) emit('update:modelValue', false)
}
const canAdvance = computed(
  () =>
    ready.value &&
    !submitting.value &&
    !receipt.value &&
    selected.value.length > 0 &&
    selected.value.length === picked.value.size &&
    selected.value.every(eligible) &&
    (!confirming.value || (!!purpose.value.trim() && purpose.value.length <= 512))
)
const advance = async () => {
  if (!canAdvance.value) return
  if (!confirming.value) {
    removed.value = 0
    submissionError.value = ''
    confirming.value = true
    return
  }
  const active = generation
  const businessFileIds = selected.value.map((file) => file.id)
  const current = currentCount.value
  submitting.value = true
  try {
    const result = await props.submitRequest({ businessFileIds, purpose: purpose.value.trim() })
    if (active !== generation) return
    if (!result.requestId || !result.status)
      throw new Error('未能核实申请编号和审批状态，请查看“我发起的”确认提交结果。')
    receipt.value = { ...result, total: businessFileIds.length, current }
    emit('success', result)
  } catch (error) {
    if (active !== generation) return
    submissionError.value = resolveRegistrationCertificateUserMessage(error, '申请提交失败，请核对材料状态后重新确认。')
    confirming.value = false
    awaitingRefresh.value = true
    showAll()
    emit('refresh')
  } finally {
    if (active === generation) submitting.value = false
  }
}
</script>

<style scoped>
*{box-sizing:border-box}
.application{color:#263942;font:14px/1.55 "Microsoft YaHei","PingFang SC",sans-serif;--green:#007d70;--line:#e1e8eb;--muted:#627480}
button,input,textarea{font:inherit;color:inherit}
button{cursor:pointer;background:white;border:1px solid #d6dfe3;border-radius:5px;padding:7px 15px}
button:hover:not(:disabled){color:var(--green);border-color:var(--green)}
button:disabled{opacity:.48;cursor:not-allowed}
button:focus-visible,input:focus-visible,textarea:focus-visible{outline:2px solid #00a591;outline-offset:2px}
header,footer,.row,.tools,.tabs,.identity,.file,.group{display:flex;align-items:center;gap:12px}
header,footer,.tools,.group{justify-content:space-between}
.tabs button,.link{border:0;background:none;padding:5px 15px}
.link{padding:3px;color:var(--green)}
main{background:white;border-radius:0 0 10px 10px;overflow:hidden}
header{padding:19px 24px 16px}
h1{font-size:21px;margin:0}
small,.muted{font-size:12px;color:var(--muted)}
.primary{background:var(--green);color:white;border-color:var(--green);padding:8px 20px}
.primary:hover:not(:disabled){background:#006458;color:white}
.identity{margin:0 24px;background:#f3f8f8;border:1px solid #dfedeb;border-radius:6px;padding:13px 16px}
.badge{font-weight:600;border:1px solid #b8dfd8;background:#e2f5f0;color:#00766a;border-radius:5px;padding:4px 10px}
.id{font-variant-numeric:tabular-nums;color:#526773;margin-left:auto}
.steps{display:flex;margin-left:auto;align-items:center;gap:10px;color:#72838c;font-size:13px}
.steps b{color:var(--green)}
.steps i{width:30px;border-top:1px solid #cbd8dc}
.content{padding:0 24px 18px}
.tools{padding:13px 0 9px;flex-wrap:wrap}
.tabs{gap:3px}
.tabs button{border-radius:5px;padding:7px 12px;font-size:13px}
.tabs .active{color:var(--green);font-weight:bold;background:#e6f6f2}
.search{border:1px solid #d8e2e5;border-radius:5px;padding:7px 11px;width:245px;font-size:13px}
.box{border:1px solid var(--line);border-radius:6px;overflow:auto;max-height:clamp(285px,48vh,590px);scrollbar-width:thin}
table{min-width:760px;width:100%;border-spacing:0;font-size:13px;text-align:left;table-layout:fixed}
td,th{padding:9px 10px;border-bottom:1px solid #edf1f3;overflow-wrap:anywhere}
th{background:#f4f6f8;color:#536672;font-weight:500;position:sticky;top:0;z-index:1}
.check{width:46px;text-align:center}
tbody:last-child tr:last-child td{border:0}
.grp td{text-align:left;padding:7px 14px;background:#f6faf9;color:#385952}
.group b{border-left:3px solid #079984;padding-left:9px}
.group label{display:flex;align-items:center;gap:6px;color:var(--green);cursor:pointer}
.group small{margin-left:8px}
.file{gap:8px}
.file span{min-width:0}
.tag{font-size:12px;padding:3px 8px;background:#edf2f5;color:#586a78;border-radius:4px;white-space:normal}
.AVAILABLE{background:#ebf4ff;color:#2662ab}
.AUTHORIZED{background:#e4f6ef;color:#107354}
.PENDING{background:#fff3db;color:#946009}
.REJECTED,.WITHDRAWN{background:#fff0ee;color:#a54c3b}
input[type=checkbox]{width:16px;height:16px;vertical-align:middle;margin:0;accent-color:var(--green);cursor:pointer}
input:disabled{cursor:not-allowed}
tr.pick{cursor:pointer}
tr.pick:hover td{background:#f4fbfa}
tr.checked td{background:#ebf9f6}
footer{padding:15px 24px;border-top:1px solid var(--line);background:#fcfdfd;flex-wrap:wrap}
footer b{color:var(--green)}
.empty{text-align:center;padding:34px;color:var(--muted)}
textarea{width:100%;padding:11px;border:1px solid #cedbdf;border-radius:5px;resize:vertical;min-height:76px}
h3{font-size:15px;margin:16px 0 9px}
.done{text-align:center;padding:40px 14px}
.tick{color:var(--green);background:#e1f6ef;font-size:32px;border-radius:50%;width:56px;line-height:56px;margin:auto}
.hint{margin:10px 0 0;color:var(--muted);font-size:13px}
.row{flex-wrap:wrap}
.error{color:#b53d30}
.nowrap{white-space:nowrap}

.close{font:24px/1 sans-serif}
.reason,details{display:block; margin-top:4px; font-size:12px}
summary{color:var(--green);cursor:pointer}
.done h2{font-size:19px;margin:16px 0}
.done p{margin:10px 0}
.done .primary{margin-top:10px}
.identity{overflow-wrap:anywhere}
.identity .badge{flex:none}
.id{text-align:right}
.error{overflow-wrap:anywhere}

@media(max-width:800px){header,.identity,.tools,footer{flex-wrap:wrap;gap:8px}
.steps{display:none}
header,footer{padding:14px}
.identity{margin:0 12px;padding:10px}
.id{margin:0}
.content{padding:0 12px 12px}
.tabs{flex-wrap:wrap}
.tabs button{padding:5px 7px}
.search{width:100%}
.box{max-height:50vh}
.row{gap:6px}
.group{justify-content:flex-start;gap:20px}
}


</style>
