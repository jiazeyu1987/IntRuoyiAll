<template>
  <el-dialog
    :model-value="true"
    :title="`更新 · ${order.workOrderCode}`"
    width="min(720px, 94vw)"
    :close-on-click-modal="false"
    :close-on-press-escape="!saving"
    :show-close="!saving"
    @close="emit('close')"
  >
    <div class="scope">
      <el-checkbox v-model="route" :disabled="saving || !qa" @change="changeScope">工艺流程</el-checkbox>
      <el-checkbox v-model="qa" :disabled="saving || !route" @change="changeScope">检验规程</el-checkbox>
    </div>
    <div v-loading="loading" class="preview">
      <el-alert v-if="failure" type="error" :title="failure" :closable="false" />
      <template v-if="preview">
        <div class="versions">
          <span v-if="route">工艺流程：{{ preview.routeFrom }} → {{ preview.routeTo }}</span>
          <span v-if="qa">产品检验规程：{{ preview.qaFrom }} → {{ preview.qaTo }}</span>
        </div>
        <el-form v-if="preview.materialChoices.length" label-position="top">
          <el-form-item v-for="group in preview.materialChoices" :key="group.key" :label="group.label">
            <el-select v-model="selections[group.key]" :disabled="saving" placeholder="选择新版工序用料" @change="refresh">
              <el-option v-for="(name, id) in group.options" :key="id" :label="name" :value="String(id)" />
            </el-select>
          </el-form-item>
        </el-form>
        <template v-if="preview.previewHash">
          <el-table :data="preview.changes" max-height="32vh" size="small" border>
            <el-table-column prop="subject" label="工序或检验项目" min-width="160" />
            <el-table-column prop="action" label="处理方式" min-width="120" />
            <el-table-column prop="impact" label="更新影响" min-width="200" />
          </el-table>
          <p>原报工、签名和检验记录保留。新项目及要求变化的已检项目须按新版检验，进度可能下降。</p>
          <el-input
            v-model="reason"
            type="textarea"
            :rows="2"
            maxlength="300"
            show-word-limit
            :disabled="saving"
            placeholder="请填写更新原因"
            aria-label="更新原因"
          />
          <el-checkbox v-model="confirmed" :disabled="saving">已核对历史记录、进度变化及补检要求</el-checkbox>
        </template>
        <el-alert v-else-if="!preview.materialChoices.length" type="info" title="所选内容已是最新正式版本" :closable="false" />
      </template>
    </div>
    <template #footer>
      <el-button :disabled="saving" @click="emit('close')">取消</el-button>
      <el-button v-if="failure" type="primary" @click="changeScope">重新预览</el-button>
      <el-button v-else type="primary" :loading="saving" :disabled="!canSave" @click="submit">确认更新</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { requireExactJavaLong } from '@/utils/exactJavaLong'
import {
  previewActiveOrderUpdate,
  updateActiveOrder,
  type ActiveOrderUpdatePreview,
  type TeamLeaderActiveOrderRespVO
} from '@/api/mes/pro/processpool/teamLeader'

const props = defineProps<{
  order: TeamLeaderActiveOrderRespVO
  errorMessage: (error: unknown, message: string) => string
}>()
const emit = defineEmits<{ close: []; updated: [] }>()
const route = ref(true)
const qa = ref(true)
const loading = ref(false)
const saving = ref(false)
const failure = ref('')
const selections = ref<Record<string, string>>({})
const preview = ref<ActiveOrderUpdatePreview>()
const confirmed = ref(false)
const reason = ref('')
const canSave = computed(() => !loading.value && !saving.value && !!preview.value?.previewHash &&
  confirmed.value && !!reason.value.trim())
let generation = 0

function scope() {
  if (props.order.version == null) throw new Error('订单版本缺失，请刷新列表')
  return {
    activeOrderId: requireExactJavaLong(props.order.id, '活跃订单编号'),
    expectedVersion: props.order.version,
    route: route.value,
    qa: qa.value,
    materialSelections: { ...selections.value }
  }
}

function changeScope() {
  selections.value = {}
  refresh()
}

async function refresh() {
  const current = ++generation
  loading.value = true
  confirmed.value = false
  preview.value = undefined
  failure.value = ''
  try {
    const result = await previewActiveOrderUpdate(scope())
    if (current === generation) preview.value = result
  } catch (error) {
    if (current === generation) failure.value = props.errorMessage(error, '预览更新失败')
  } finally {
    if (current === generation) loading.value = false
  }
}

async function submit() {
  const previewHash = preview.value?.previewHash
  if (!canSave.value || !previewHash) return
  saving.value = true
  try {
    const updated = await updateActiveOrder({ ...scope(), previewHash, confirmed: true, reason: reason.value.trim() })
    if (updated !== true) throw new Error('未收到更新成功回执，请刷新核对订单')
    emit('updated')
  } catch (error) {
    preview.value = undefined
    confirmed.value = false
    failure.value = props.errorMessage(error, '更新失败，请重新预览')
  } finally {
    saving.value = false
  }
}

onMounted(refresh)
</script>

<style scoped>
.scope, .versions { display: flex; flex-wrap: wrap; gap: 8px 24px; }
.preview { min-height: 70px; }
.versions { margin: 8px 0 16px; color: var(--el-text-color-regular); }
p { color: var(--el-text-color-secondary); line-height: 1.6; }
</style>
