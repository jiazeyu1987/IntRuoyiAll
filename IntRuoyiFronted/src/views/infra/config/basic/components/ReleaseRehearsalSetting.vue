<template>
  <el-form-item v-if="inScope || error" label="放行演练必检限制">
    <div>
      <el-switch
        v-if="row"
        v-model="required"
        :disabled="!canUpdate || saving"
        :loading="saving"
        active-text="开启"
        inactive-text="关闭"
        aria-label="放行演练必检限制"
        @change="save"
      />
      <div v-if="inScope" class="text-13px text-[var(--el-text-color-secondary)]">
        开启时执行正式放行校验。关闭后，指定六单可直接点“放行”完成生产和上市测试签名，无需开启测试模式。签名保留异常和意见，不改变正式放行状态。
      </div>
      <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
    </div>
  </el-form-item>
</template>

<script setup lang="ts">
import { getTenantList } from '@/api/system/tenant'
import { authContextRevision, getTenantId, getVisitTenantId } from '@/utils/auth'
import { getConfigPage, updateConfig, type ConfigVO } from '@/api/infra/config'

defineProps<{ canUpdate: boolean }>()
const key = 'mes.release.rehearsal.inspection-required'
const row = ref<ConfigVO>()
const required = ref(true)
const saving = ref(false)
const inScope = ref(false)
const error = ref('')
const message = useMessage()

watch(
  authContextRevision,
  async (_, __, onCleanup) => {
    let active = true
    onCleanup(() => {
      active = false
    })
    inScope.value = false
    row.value = undefined
    error.value = ''
    try {
      if (getVisitTenantId()) return
      const tenant = (await getTenantList()).find(
        (t: { id: number }) => String(t.id) === String(getTenantId())
      )
      if (!active || tenant?.name !== '测试A') return
      inScope.value = true
      const params = { pageNo: 1, pageSize: 2, key }
      const page = await getConfigPage(params)
      if (!active) return
      const matches = page.list.filter((item: ConfigVO) => item.key === key)
      if (matches.length !== 1 || !['true', 'false'].includes(matches[0].value)) {
        throw new Error('请检查放行演练必检限制的配置迁移和参数值。')
      }
      row.value = matches[0]
      required.value = matches[0].value === 'true'
    } catch (e) {
      if (active) error.value = e instanceof Error ? e.message : '无法读取放行演练设置。'
    }
  },
  { immediate: true }
)

const save = async () => {
  if (saving.value || !row.value) return
  const previous = row.value
  const value = String(required.value)
  saving.value = true
  error.value = ''
  try {
    await updateConfig({ ...previous, value })
    if (row.value !== previous) return
    row.value = { ...previous, value }
    message.success('放行演练限制已保存，请刷新放行页面。')
  } catch (e) {
    if (row.value !== previous) return
    required.value = previous.value === 'true'
    error.value = e instanceof Error ? e.message : '保存失败，请重新加载基础配置核对。'
  } finally {
    saving.value = false
  }
}
</script>
