<template>
  <ContentWrap>
    <el-form inline>
      <el-form-item label="日志来源">
        <el-select :model-value="selected?.internal ? undefined : selected?.id" :placeholder="selected?.internal ? selected.label : '请选择日志来源'" class="!w-320px" filterable @change="selectSource">
          <el-option-group v-for="group in groups" :key="group.label" :label="group.label">
            <el-option v-for="source in group.sources" :key="source.id" :label="source.label" :value="source.id" />
          </el-option-group>
        </el-select>
      </el-form-item>
    </el-form>
    <el-alert
      v-if="!selected"
      title="当前日志来源不存在或无权访问，请选择已授权的日志来源。"
      type="error"
      :closable="false"
    />
  </ContentWrap>
  <component v-if="selected?.component" :is="selected.component" :key="route.fullPath" />
  <BusinessLogPanel v-else-if="selected?.read" :source="selected" :key="route.fullPath" />
</template>
<script lang="ts" setup>
import { hasPermission } from '@/directives/permission/hasPermi'
import { logSources } from './logSources'
import BusinessLogPanel from './BusinessLogPanel.vue'

defineOptions({ name: 'SystemOperateLog' })

const route = useRoute()
const router = useRouter()
const authorized = computed(() => logSources.filter(source =>
  source.permissions.length === 0 || hasPermission(source.permissions)
))
const allowed = computed(() => authorized.value.filter(source => !source.internal))
const groups = computed(() => {
  const labels = [...new Set(allowed.value.map(source => source.group || '其他日志'))]
  return labels.map(label => ({ label, sources: allowed.value.filter(source => (source.group || '其他日志') === label) }))
})
const selected = computed(() => {
  if (route.query.logSource !== undefined) {
    return authorized.value.find(source => source.id === route.query.logSource)
  }
  return allowed.value.find(source => source.id === 'system') ?? allowed.value[0]
})
const selectSource = async (id: string) => {
  if (!allowed.value.some(source => source.id === id)) return
  await router.replace({ path: route.path, query: { logSource: id } })
}
</script>
