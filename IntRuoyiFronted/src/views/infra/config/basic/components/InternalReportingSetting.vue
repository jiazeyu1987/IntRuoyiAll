<template>
  <el-card shadow="never" class="mt-16px">
    <div class="flex items-center gap-16px">
      <span>内部工序报工</span>
      <el-switch
        aria-label="内部工序报工"
        :model-value="enabled"
        :disabled="!canUpdate || enabled === undefined || saving"
        :loading="saving"
        @change="save"
      />
    </div>
  </el-card>
</template>

<script setup lang="ts">
import { setInternalReporting, useInternalReporting } from '@/hooks/web/useInternalReporting'

defineProps<{ canUpdate: boolean }>()
const enabled = useInternalReporting()
const saving = ref(false)
const message = useMessage()
const save = async (value: boolean | string | number) => {
  if (typeof value !== 'boolean' || saving.value || enabled.value === undefined) return
  saving.value = true
  try {
    await setInternalReporting(value)
    message.success('已保存')
  } catch (error) {
    message.error(error instanceof Error ? error.message : '内部工序报工设置保存失败')
  } finally {
    saving.value = false
  }
}
</script>
