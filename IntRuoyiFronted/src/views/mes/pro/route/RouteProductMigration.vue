<template>
  <el-dialog
    v-model="visible" append-to-body :title="product ? '跨路线迁移产品' : '产品迁移单'"
    width="min(860px, 94vw)" :close-on-click-modal="false" :close-on-press-escape="!loading"
    :show-close="!loading" @closed="closed">
    <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="mb-12px" />
    <el-form v-if="correcting" label-position="top" :disabled="loading || publishing">
      <p>只调整没有产品 BOM 和工序 BOM 的产品。存在未完成的工艺版本时不能保存。</p>
      <el-checkbox v-model="futureOnly" @change="correction = undefined">保留活跃订单的原工艺</el-checkbox>
      <p>{{ futureOnly ? '已加入活跃订单的继续使用原工艺。生效后新加入的使用新工艺，包括只排产、未投产的工单。已排产但未投产的工单，请在入池前重排。重排成功后，排产计划才会切换到新工艺。' : '有在制、排产或未结束批次时，整批不能保存。' }}</p>
      <el-form-item label="每行三列：物料编码、来源流程编码、目标流程编码。用制表符或英文逗号分隔，不含表头，最多 100 项。">
        <el-input
          v-model="manifest" type="textarea" :rows="5" aria-label="归属纠正清单"
          placeholder="物料编码,ID-GYLC-0001,IDI-GYLC-0001" @input="correction = undefined" />
      </el-form-item>
      <el-form-item label="纠正原因" required>
        <el-input v-model="reason" maxlength="300" show-word-limit />
      </el-form-item>
      <template v-if="correction">
        <p>{{ correction.sourceLabel }} · 共 {{ correction.checks.length }} 项。{{ correction.fingerprint ? '保存草稿后，请在迁移单中发布整批。' : '存在阻塞，未保存任何一项。' }}</p>
        <el-table :data="correction.checks" max-height="280" row-key="itemCode">
          <el-table-column prop="itemCode" label="物料编码" min-width="160" />
          <el-table-column prop="specification" label="型号" />
          <el-table-column prop="targetCode" label="目标流程" min-width="145" />
          <el-table-column label="检查结果" min-width="180">
            <template #default="{ row }">
              <el-text v-if="row.problem" type="danger">{{ row.problem }}</el-text>
              <el-text v-else-if="row.warning" type="warning">{{ row.warning }}</el-text>
              <el-text v-else type="success">通过</el-text>
            </template>
          </el-table-column>
        </el-table>
      </template>
    </el-form>
    <el-form v-else-if="product" label-position="top" :disabled="loading || publishing">
      <el-form-item label="迁出产品">
        {{ product.itemCode }} · {{ product.itemName }} · {{ product.specification }}
      </el-form-item>
      <el-form-item label="目标路线" required>
        <el-select v-model="target" filterable placeholder="搜索已启用的工艺流程" class="w-full" @change="resetPreview">
          <el-option
            v-for="route in targets" :key="route.id" :value="route.id!" :disabled="!!route.pendingStatus"
            :label="`${route.code} / ${route.name} · ${route.activeRouteVersionNo}${route.pendingStatus ? '（有未完成版本）' : ''}`" />
        </el-select>
      </el-form-item>
      <el-checkbox v-model="futureOnly" @change="resetPreview">保留活跃订单的原工艺（仅限无 BOM 产品）</el-checkbox>
      <p v-if="futureOnly">已加入活跃订单的继续使用原工艺。生效后新加入的使用新工艺，包括只排产、未投产的工单。已排产但未投产的工单，请在入池前重排。重排成功后，排产计划才会切换到新工艺。</p>
      <el-form-item label="迁移原因" required>
        <el-input v-model="reason" type="textarea" maxlength="300" show-word-limit :rows="2" placeholder="请说明为什么要更换路线" />
      </el-form-item>
      <el-alert
        v-if="preview" :type="preview.warning ? 'warning' : 'success'" :closable="false" show-icon
        :title="`${preview.itemCode}（${preview.specification}）及 ${preview.bomCount} 行工序 BOM`">
        <div>{{ preview.sourceLabel }} → {{ preview.targetLabel }}</div>
        <div v-if="preview.warning">{{ preview.warning }}</div>
        <div v-else>{{ futureOnly ? '已通过活跃订单快照检查。' : '未发现未结束订单或冲突版本。' }}</div>
        <div>送审和生效时会再次检查。</div>
      </el-alert>
      <p>保存草稿不会解绑。关闭审批时发布立即生效，开启审批时需审批通过后生效。历史订单保留原版本。</p>
    </el-form>
    <template v-else>
      <el-button v-if="canEdit" type="primary" plain :disabled="loading || publishing" @click="beginCorrection">批量纠正归属（无 BOM）</el-button>
      <p>未结束的迁移单排在前面。同一纠正单的产品整批发布、一起生效。审批中的迁移请在审批中心处理。</p>
      <el-table v-loading="loading" :data="entries" row-key="id" max-height="420" empty-text="暂无产品迁移单">
        <el-table-column label="产品 / 型号" min-width="145">
          <template #default="{ row }">{{ row.itemCode }}<br />{{ row.specification }}<br />BOM {{ row.bomCount }} 行</template>
        </el-table-column>
        <el-table-column label="迁移方向 / 原因" min-width="260">
          <template #default="{ row }">
            <div>从 {{ row.sourceLabel }}</div><div>到 {{ row.targetLabel }}</div>
            <div class="migration-reason">{{ row.reason }}</div>
            <div v-if="row.decisionReason">审批意见：{{ row.decisionReason }}</div>
          </template>
        </el-table-column>
        <el-table-column label="迁移单" width="112">
          <template #default="{ row }">{{ row.correctionId ? `整批 #${row.correctionId}` : `#${row.id}` }}<br />{{ statusName(row) }}<div v-if="row.futureOnly">保留活跃订单原工艺</div></template>
        </el-table-column>
        <el-table-column v-if="maySubmit || mayCancel" label="操作" width="146">
          <template #default="{ row }">
            <template v-if="row.status === 'DRAFT' && isHead(row)">
              <el-button v-if="maySubmit" type="primary" link :disabled="loading || publishing" @click="decide(row, 'submit')">发布</el-button>
              <el-button v-if="mayCancel" type="danger" link :disabled="loading || publishing" @click="decide(row, 'cancel')">作废</el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>
    </template>
    <template #footer>
      <el-button :disabled="loading" @click="visible = false">关闭</el-button>
      <template v-if="correcting">
        <el-button :disabled="loading" @click="correcting = false">返回迁移单</el-button>
        <el-button :loading="loading" :disabled="!manifest.trim() || publishing" @click="checkCorrection">检查整批</el-button>
        <el-button
          type="primary" :loading="loading" :disabled="!correction?.fingerprint || !reason.trim() || publishing"
          @click="saveCorrection">保存纠正草稿</el-button>
      </template>
      <el-button v-else-if="!product" :loading="loading" @click="refresh">刷新迁移单</el-button>
      <el-button v-else-if="!preview" type="primary" :loading="loading" :disabled="target == null || publishing" @click="inspect">检查迁移影响</el-button>
      <el-button v-else type="primary" :loading="loading" :disabled="!reason.trim() || publishing" @click="create">保存迁移草稿</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import request from '@/config/axios'
import type { MesRouteId } from '@/api/mes/pro/route'
import type { ProRouteProductVO } from '@/api/mes/pro/route/product'
import { RouteTreeApi, type RouteTreeNode } from '@/api/mes/pro/route/tree'
import { hasPermission } from '@/directives/permission/hasPermi'
import { isRouteConfirmCancel, resolveRouteOperationErrorMessage } from './routeError'

type Impact = {
  itemCode: string; specification: string; bomCount: number; sourceLabel: string; targetLabel: string
}
type Preview = Impact & { fingerprint: string; warning?: string }
const statuses = { DRAFT: '草稿', PENDING: '审批中', APPLIED: '已生效', REJECTED: '已驳回', CANCELLED: '已作废' }
type Entry = Impact & { futureOnly?: boolean; id: MesRouteId; correctionId?: MesRouteId; status: keyof typeof statuses; reason: string; decisionReason?: string }
type Correction = {
  sourceLabel: string; fingerprint?: string
  checks: { itemCode: string; targetCode: string; specification: string; problem?: string; warning?: string }[]
}
const futureOnly = ref(false)
const correcting = ref(false), manifest = ref(''), correction = ref<Correction>()
const isHead = (row: Entry) => row.correctionId == null || String(row.correctionId) === String(row.id)
const statusName = (row: Entry) => statuses[row.status]
const props = defineProps<{ routeId: number; publishing: boolean; canEdit: boolean }>()
const emit = defineEmits<{ busy: [value: boolean]; changed: [] }>()
const message = useMessage()
const base = '/mes/pro/route-product/migration'
const maySubmit = computed(() => props.canEdit && hasPermission(['mes:pro-route:version-submit']))
const mayCancel = computed(() => hasPermission(['mes:pro-route:update']) && hasPermission(['mes:pro-route:version-cancel']))
const visible = ref(false), loading = ref(false), error = ref('')
const product = ref<ProRouteProductVO>(), target = ref<number>(), reason = ref('')
const targets = ref<RouteTreeNode[]>([]), preview = ref<Preview>(), entries = ref<Entry[]>([])
let disposed = false
onBeforeUnmount(() => { disposed = true })
const closed = () => {
  emit('busy', false)
  if (entries.value.some(row => row.status === 'APPLIED')) emit('changed')
}
const run = async (task: () => Promise<void>) => {
  if (loading.value || disposed || props.publishing) return
  loading.value = true
  error.value = ''
  try { await task() } catch (failure) {
    if (!isRouteConfirmCancel(failure)) {
      preview.value = undefined
      correction.value = undefined
      error.value = resolveRouteOperationErrorMessage(failure, '迁移操作失败，请重新检查')
    }
  } finally { loading.value = false }
}
const loadEntries = async () => {
  entries.value = []
  entries.value = await request.get<Entry[]>({ url: `${base}/list`, params: { routeId: props.routeId } })
}
const refresh = () => run(loadEntries)
const open = (row?: ProRouteProductVO) => run(async () => {
  if (row && !props.canEdit) throw new Error('没有迁移草稿编辑权限')
  emit('busy', true)
  visible.value = true
  correcting.value = false
  futureOnly.value = false
  product.value = row
  preview.value = undefined
  target.value = undefined
  reason.value = ''
  targets.value = []
  entries.value = []
  if (!row) return loadEntries()
  const routes = await RouteTreeApi.list()
  targets.value = routes.filter(route => route.id != null && String(route.id) !== String(props.routeId) &&
    route.status === 0 && route.nodeType === 'FLOW' && route.activeRouteVersionId != null)
  if (!targets.value.length) throw new Error('没有其他已启用且有正式版本的流程')
})
const resetPreview = () => { preview.value = undefined; error.value = '' }
const selection = () => {
  if (!props.canEdit || !product.value || target.value == null || disposed) throw new Error('请重新选择产品和目标路线')
  return { itemId: product.value.itemId, sourceRouteId: props.routeId, targetRouteId: target.value, futureOnly: futureOnly.value }
}
const inspect = () => run(async () => {
  preview.value = await request.post<Preview>({ url: `${base}/preview`, data: selection() })
})
const create = () => run(async () => {
  if (!preview.value || !reason.value.trim()) throw new Error('请先检查迁移影响并填写原因')
  const id = await request.post<MesRouteId>({ url: `${base}/create`,
    data: { selection: selection(), fingerprint: preview.value.fingerprint, reason: reason.value.trim() } })
  message.success(`迁移草稿 #${id} 已保存，尚未生效`)
  product.value = undefined
  await loadEntries()
})
const beginCorrection = () => {
  if (loading.value || props.publishing || !props.canEdit || disposed) return
  futureOnly.value = false
  correcting.value = true
  manifest.value = reason.value = error.value = ''
  correction.value = undefined
}
const correctionSelection = () => {
  if (!correcting.value || !props.canEdit) throw new Error('请重新打开批量纠正')
  const rows = manifest.value.trim().split(/\r?\n/)
  if (rows.length > 100) throw new Error('每批最多 100 项')
  const seen = new Set<string>()
  const lines = rows.map((line, index) => {
    const fields = line.split(/[,\t]/).map(value => value.trim())
    if (fields.length !== 3 || fields.some(value => !value)) throw new Error(`第 ${index + 1} 行需要完整的三列编码`)
    const [itemCode, sourceCode, targetCode] = fields
    if (seen.has(itemCode)) throw new Error(`物料重复：${itemCode}`)
    seen.add(itemCode)
    return { itemCode, sourceCode, targetCode }
  })
  return { sourceRouteId: props.routeId, lines, futureOnly: futureOnly.value }
}
const checkCorrection = () => run(async () => {
  correction.value = await request.post<Correction>({ url: `${base}/correction/preview`, data: correctionSelection() })
})
const saveCorrection = () => run(async () => {
  if (!correction.value?.fingerprint || !reason.value.trim()) throw new Error('请先通过整批检查并填写纠正原因')
  const id = await request.post<MesRouteId>({ url: `${base}/correction/create`, data: {
    selection: correctionSelection(), fingerprint: correction.value.fingerprint, reason: reason.value.trim()
  } })
  message.success(`纠正草稿 #${id} 已保存，尚未生效`)
  correcting.value = false
  await loadEntries()
})
const decide = (row: Entry, action: 'submit' | 'cancel') => run(async () => {
  if (!isHead(row) || row.status !== 'DRAFT' || !(action === 'submit' ? maySubmit.value : mayCancel.value)) throw new Error('当前不能操作此迁移单')
  const label = action === 'submit' ? '发布' : '作废'
  const scope = row.correctionId == null ? `${row.itemCode}：${row.sourceLabel} → ${row.targetLabel}`
    : `整批纠正共 ${entries.value.filter(entry => entry.correctionId === row.correctionId).length} 项，所有明细一起处理`
  const notice = action === 'submit' ? '。关闭审批时立即生效，开启审批时提交审批。历史订单不变。' : '。'
  const rule = row.futureOnly && action === 'submit' ? '。活跃订单保留原工艺，生效后新加入的使用新工艺' : ''
  await message.confirm(`${scope}${rule}${notice}确认${label}？`, `${label} #${row.id}`)
  if (disposed || props.publishing) throw new Error('流程状态已变化，请重新打开迁移单')
  const result = await request.post({ url: `${base}/${action}`, params: { id: row.id } })
  if (action === 'cancel') message.success('迁移草稿已作废')
  else if (result === 'APPLIED') message.success('产品迁移已发布生效')
  else if (result === 'PENDING') message.success('已提交审批，流程暂未变更')
  else throw new Error('未确认迁移发布结果，请刷新迁移单核对状态')
  await loadEntries()
})
defineExpose({ open })
</script>

<style scoped>
.migration-reason { margin-top: 4px; color: var(--el-text-color-secondary); overflow-wrap: anywhere; }
</style>
