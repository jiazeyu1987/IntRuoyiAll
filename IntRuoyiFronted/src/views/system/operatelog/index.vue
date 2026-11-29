<template>
  <ContentWrap>
    <el-form inline>
      <el-form-item label="日志来源">
        <el-select :model-value="selected?.id" class="!w-320px" @change="selectSource">
          <el-option v-for="source in allowed" :key="source.id" :label="source.label" :value="source.id" />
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
  <component v-if="selected" :is="selected.component" :key="route.fullPath" />
</template>
<script lang="ts" setup>
import { hasPermission } from '@/directives/permission/hasPermi'
import { logSources } from './logSources'

defineOptions({ name: 'SystemOperateLog' })

const route = useRoute()
const router = useRouter()
// This repair connects only the existing system and DCC panels.
const allowed = computed(() => logSources.filter(source =>
  ['system', 'dcc'].includes(source.id) && !source.internal && hasPermission(source.permissions)
))
const selected = computed(() => {
  if (route.query.logSource !== undefined) {
    return allowed.value.find(source => source.id === route.query.logSource)
  }
  return allowed.value[0]
})
const selectSource = async (id: string) => {
  if (!allowed.value.some(source => source.id === id)) return
  await router.replace({ path: route.path, query: { logSource: id } })
}
</script>
