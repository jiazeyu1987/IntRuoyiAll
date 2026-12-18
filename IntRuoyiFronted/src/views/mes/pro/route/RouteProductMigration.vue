<template>
  <el-dialog v-model="visible" append-to-body :title="product ? '跨路线迁移产品' : '产品迁移单'"
    width="min(860px, 94vw)" :close-on-click-modal="false" :close-on-press-escape="!loading"
    :show-close="!loading" @closed="closed">
    <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="mb-12px" />
    <el-form v-if="product" label-position="top" :disabled="loading || publishing">
      <el-form-item label="迁出产品">
        {{ product.itemCode }} · {{ product.itemName }} · {{ product.specification }}
      </el-form-item>
      <el-form-item label="目标路线" required>
        <el-select v-model="target" filterable placeholder="搜索已启用的工艺流程" class="w-full" @change="resetPreview">
          <el-option v-for="route in targets" :key="route.id" :value="route.id!" :disabled="!!route.pendingStatus"
            :label="`${route.code} / ${route.name} · ${route.activeRouteVersionNo}${route.pendingStatus ? '（有未完成版本）' : ''}`" />
        </el-select>
      </el-form-item>
      <el-form-item label="迁移原因" required>
        <el-input v-model="reason" type="textarea" maxlength="300" show-word-limit :rows="2" placeholder="请说明为什么要更换路线" />
      </el-form-item>
      <el-alert v-if="preview" type="success" :closable="false" show-icon
        :title="`${preview.itemCode}（${preview.specification}）及 ${preview.bomCount} 行工序 BOM`">
        <div>{{ preview.sourceLabel }} → {{ preview.targetLabel }}</div>
        <div>未发现未结束订单或冲突版本。送审和生效时会再次检查。</div>
      </el-alert>
      <p>保存草稿不会解绑。提交后须由另一位有发布权限的审批人通过，两条路线才会同时生效。历史订单保留原版本。</p>
    </el-form>
    <template v-else>
      <p>未结束的迁移单排在前面，最多显示 100 条。审批中的迁移请在审批中心处理。</p>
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
          <template #default="{ row }">#{{ row.id }}<br />{{ statusName(row) }}</template>
        </el-table-column>
        <el-table-column v-if="maySubmit || mayCancel" label="操作" width="146">
          <template #default="{ row }">
            <template v-if="row.status === 'DRAFT'">
              <el-button v-if="maySubmit" type="primary" link :disabled="loading || publishing" @click="decide(row, 'submit')">提交审批</el-button>
              <el-button v-if="mayCancel" type="danger" link :disabled="loading || publishing" @click="decide(row, 'cancel')">作废</el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>
    </template>
    <template #footer>
      <el-button :disabled="loading" @click="visible = false">关闭</el-button>
      <el-button v-if="!product" :loading="loading" @click="refresh">刷新迁移单</el-button>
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
type Preview = Impact & { fingerprint: string }
const statuses = { DRAFT: '草稿', PENDING: '审批中', APPLIED: '已生效', REJECTED: '已驳回', CANCELLED: '已作废' }
type Entry = Impact & { id: MesRouteId; status: keyof typeof statuses; reason: string; decisionReason?: string }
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
  return { itemId: product.value.itemId, sourceRouteId: props.routeId, targetRouteId: target.value }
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
const decide = (row: Entry, action: 'submit' | 'cancel') => run(async () => {
  if (row.status !== 'DRAFT' || !(action === 'submit' ? maySubmit.value : mayCancel.value)) throw new Error('当前不能操作此迁移单')
  const label = action === 'submit' ? '提交审批' : '作废'
  await message.confirm(`${row.itemCode}：${row.sourceLabel} → ${row.targetLabel}，确认${label}？`, `${label} #${row.id}`)
  if (disposed || props.publishing) throw new Error('流程状态已变化，请重新打开迁移单')
  await request.post({ url: `${base}/${action}`, params: { id: row.id } })
  message.success(action === 'submit' ? '已提交审批，两条路线暂未变更' : '迁移草稿已作废')
  await loadEntries()
})
defineExpose({ open })
</script>

<style scoped>
.migration-reason { margin-top: 4px; color: var(--el-text-color-secondary); overflow-wrap: anywhere; }
</style>
