<template>
  <div v-if="error" role="alert" class="completion-record-error">
    {{ error }}
    <el-button type="primary" link @click="retry++">重新加载</el-button>
  </div>
  <ActiveOrderCompletionExceptions v-else-if="result" :result="result" />
  <div v-else role="status">正在读取完工异常记录…</div>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import {
  getTeamLeaderActiveOrderCompletionExceptions,
  type TeamLeaderActiveOrderCompletionExceptionsRespVO
} from '@/api/mes/pro/processpool/teamLeader'
import ActiveOrderCompletionExceptions from './ActiveOrderCompletionExceptions.vue'

const props = defineProps<{ activeOrderId: string | number }>()
const result = ref<TeamLeaderActiveOrderCompletionExceptionsRespVO>()
const error = ref('')
const retry = ref(0)

watch(
  [() => props.activeOrderId, retry],
  async ([activeOrderId], _, onCleanup) => {
    let current = true
    onCleanup(() => { current = false })
    result.value = undefined
    error.value = ''
    try {
      const record = await getTeamLeaderActiveOrderCompletionExceptions(activeOrderId, {
        isRequestContextCurrent: () => current
      })
      if (current) result.value = record
    } catch (cause) {
      if (!current) return
      error.value = `完工异常记录加载失败：${cause instanceof Error ? cause.message : '请重试'}`
    }
  },
  { immediate: true }
)
</script>

<style scoped>
.completion-record-error {
  color: var(--el-color-danger);
}
</style>
