<template>
  <span class="k-draft-actions">
    <el-tooltip content="仅保存在本机当前浏览器，包含已选文件。提交成功后自动清除。" placement="top">
      <button type="button" class="certificate-button" :disabled="busy || disabled" @click="save">
        保存本机草稿
      </button>
    </el-tooltip>
    <template v-if="exists">
      <button type="button" class="certificate-button" :disabled="busy || disabled" @click="restore">
        恢复草稿
      </button>
      <el-popconfirm title="确定删除本机保存的草稿及已选文件？" @confirm="discard">
        <template #reference>
          <el-button type="danger" link :disabled="busy || disabled">删除草稿</el-button>
        </template>
      </el-popconfirm>
    </template>
  </span>
</template>
<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { getTenantId, getVisitTenantId } from '@/utils/auth'
import { useUserStore } from '@/store/modules/user'
import type { DccRegistrationCertificateDetailVO } from '@/api/dcc/registrationCertificate'
import { draftKey, withDraftStore, type FdaChangeDraft } from './fdaChangeDraft'

const props = defineProps<{
  detail: DccRegistrationCertificateDetailVO
  requestId?: number | string
  disabled: boolean
  collect: () => FdaChangeDraft
  apply: (data: FdaChangeDraft) => void
}>()
const emit = defineEmits<{ busy: [value: boolean] }>()
const user = useUserStore()
const message = useMessage()
const exists = ref(false)
const busy = ref(false)
const scope = () => draftKey(getTenantId(), getVisitTenantId() || getTenantId(), user.getUser.id,
  props.detail, props.requestId)
let key: string[]
const ensureOwner = () => {
  if (!key || JSON.stringify(key) !== JSON.stringify(scope())) {
    throw new Error('账号或证件版本已变化，请重新打开变更表单')
  }
}
const run = async (action: () => Promise<void>) => {
  if (busy.value) return
  busy.value = true
  emit('busy', true)
  try {
    await action()
  } catch (reason) {
    message.error('本机草稿操作失败：' + (reason instanceof Error ? reason.message : String(reason)))
  } finally {
    busy.value = false
    emit('busy', false)
  }
}
onMounted(() => run(async () => {
  key = scope()
  exists.value = !!(await withDraftStore('readonly', store => store.count(key)))
}))
const save = () => run(async () => {
  ensureOwner()
  const draft = props.collect()
  await withDraftStore('readwrite', store => store.put(draft, key))
  exists.value = true
  message.success('草稿和已选文件已保存到本机当前浏览器，未提交审核')
})
const restore = () => run(async () => {
  ensureOwner()
  const draft: FdaChangeDraft | undefined = await withDraftStore('readonly', store => store.get(key))
  ensureOwner()
  if (!draft) {
    exists.value = false
    throw new Error('该草稿已不存在')
  }
  props.apply(draft)
  message.success('已恢复本机草稿，请核对 K 号和已选文件')
})
const clear = async () => {
  if (!exists.value) return
  ensureOwner()
  await withDraftStore('readwrite', store => store.delete(key))
  exists.value = false
}
const discard = () => run(async () => {
  await clear()
  message.success('本机草稿已删除')
})
defineExpose({ clear })
</script>
<style scoped>
.k-draft-actions { display: inline-flex; gap: 10px; align-items: center; }
</style>
