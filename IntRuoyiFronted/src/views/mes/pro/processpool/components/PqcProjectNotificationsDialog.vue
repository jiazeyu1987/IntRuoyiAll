<template>
  <el-dialog
    v-model="visible"
    title="项目通知设置"
    width="min(960px, 95vw)"
    append-to-body
    :close-on-click-modal="false"
    :close-on-press-escape="!saving"
    :show-close="!saving"
    @closed="emit('closed')"
  >
    <p class="description">
      活跃订单首次正式报工且仍有待检任务时，所选检验员各收到一条站内信。这里只显示和调整本组的分工。
    </p>
    <div class="toolbar">
      <el-input
        v-model="keyword"
        placeholder="搜索项目代码、名称或检验员"
        clearable
        :disabled="!!editing"
        :prefix-icon="Search"
      />
      <el-checkbox v-model="onlyUnassigned" :disabled="!!editing">仅看本组未配置</el-checkbox>
      <el-button :loading="loading" :disabled="!!editing" @click="load">刷新</el-button>
    </div>
    <el-alert v-if="error" type="error" :title="error" :closable="false" />
    <el-alert
      v-if="settings && !settings.inspectors.length"
      type="warning"
      title="本组暂无可选检验员。请先在人员管理中添加并启用有 PQC 权限的检验员。"
      :closable="false"
    />
    <el-table
      v-loading="loading"
      :data="pageRows"
      row-key="projectId"
      max-height="50vh"
      border
      empty-text="没有符合条件的项目"
    >
      <el-table-column label="项目代码" prop="projectCode" min-width="120" />
      <el-table-column label="项目名称" prop="projectName" min-width="150" />
      <el-table-column label="本组接收人" min-width="300">
        <template #default="{ row }">
          <el-select
            v-if="editing === row.projectId"
            v-model="selected"
            :disabled="saving"
            multiple
            filterable
            clearable
            placeholder="选择一名或多名检验员"
            class="w-full"
          >
            <el-option
              v-for="person in settings?.inspectors"
              :key="person.userId"
              :label="person.label"
              :value="person.userId"
            />
          </el-select>
          <div v-else class="tags">
            <el-tag v-for="id in row.activeIds" :key="id" effect="plain">{{
              names.get(id)
            }}</el-tag>
            <span v-if="!row.activeIds.length" class="muted">未配置</span>
          </div>
          <div v-if="row.inactiveCount" class="warning">
            {{ row.inactiveCount }} 人已失效，不会收到通知。保存时将移除。
          </div>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="140" fixed="right">
        <template #default="{ row }">
          <template v-if="editing === row.projectId">
            <el-button
              link
              type="primary"
              :loading="saving"
              :disabled="!row.userIds.length && !selected.length"
              @click="save(row)"
              >{{ selected.length ? '保存' : '清除配置' }}</el-button
            >
            <el-button link :disabled="saving" @click="cancel">取消</el-button>
          </template>
          <el-button
            v-else
            link
            type="primary"
            :disabled="!!editing || (!row.userIds.length && !settings?.inspectors.length)"
            @click="edit(row)"
            >{{ row.userIds.length ? '修改' : '设置接收人' }}</el-button
          >
        </template>
      </el-table-column>
    </el-table>
    <template #footer>
      <el-pagination
        v-model:current-page="page"
        :page-size="pageSize"
        :total="rows.length"
        :disabled="!!editing"
        layout="total, prev, pager, next"
      />
      <el-button :disabled="saving" @click="visible = false">关闭</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  getPqcProjectNotifications,
  savePqcProjectNotifications,
  type ProjectRecipients
} from '@/api/mes/pro/processpool/pqcProjectNotifications'

const emit = defineEmits<{ closed: [] }>()
const visible = ref(true)
const settings = ref<Awaited<ReturnType<typeof getPqcProjectNotifications>>>()
const loading = ref(false)
const saving = ref(false)
const error = ref('')
const keyword = ref('')
const onlyUnassigned = ref(false)
const pageSize = 10
const page = ref(1)
const editing = ref<string>()
const selected = ref<string[]>([])

const names = computed(() => new Map(settings.value?.inspectors.map((p) => [p.userId, p.label])))
const rows = computed(() => {
  if (!settings.value) return []
  const filter = keyword.value.trim().toLowerCase()
  return settings.value.projects
    .map((p) => {
      const activeIds = p.userIds.filter((id) => names.value.has(id))
      return { ...p, activeIds, inactiveCount: p.userIds.length - activeIds.length }
    })
    .filter((p) => {
      if (onlyUnassigned.value && p.activeIds.length) return false
      return [p.projectCode, p.projectName, ...p.activeIds.map((id) => names.value.get(id))].some(
        (value) => value?.toLowerCase().includes(filter)
      )
    })
})
const pageRows = computed(() =>
  rows.value.slice((page.value - 1) * pageSize, page.value * pageSize)
)
watch([keyword, onlyUnassigned], () => {
  page.value = 1
})

const load = async () => {
  loading.value = true
  error.value = ''
  settings.value = undefined
  try {
    settings.value = await getPqcProjectNotifications()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '项目通知设置加载失败，请刷新重试。'
  } finally {
    loading.value = false
  }
}

const edit = (row: ProjectRecipients & { activeIds: string[] }) => {
  editing.value = row.projectId
  selected.value = [...row.activeIds]
}

const cancel = () => {
  editing.value = undefined
  selected.value = []
  error.value = ''
}

const save = async (row: ProjectRecipients) => {
  if (saving.value || editing.value !== row.projectId) return
  saving.value = true
  error.value = ''
  try {
    if (!selected.value.length) {
      await ElMessageBox.confirm(`清除本组在“${row.projectName}”的全部接收人？`, '清除配置', {
        type: 'warning',
        confirmButtonText: '清除',
        cancelButtonText: '取消'
      })
    }
    if ((await savePqcProjectNotifications(row.projectId, selected.value)) !== true) {
      throw new Error('未能保存项目通知设置。')
    }
    cancel()
    ElMessage.success('已保存项目通知设置')
    await load()
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') {
      error.value = e instanceof Error ? e.message : '保存失败，请检查组员状态后重试。'
    }
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.description,
.muted {
  color: var(--el-text-color-secondary);
}
.description {
  margin: 0 0 16px;
  line-height: 1.6;
}
.toolbar,
.tags {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.toolbar,
.el-alert {
  margin-bottom: 12px;
}
.toolbar .el-input {
  width: min(340px, 100%);
}
.warning {
  color: var(--el-color-warning-dark-2);
  font-size: 12px;
}
.el-pagination {
  float: left;
  max-width: 100%;
  overflow: auto;
}
</style>
