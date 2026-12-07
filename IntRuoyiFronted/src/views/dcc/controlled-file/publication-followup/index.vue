<template>
  <div class="followup-management" data-testid="dcc-publication-followup-management">
    <ContentWrap>
      <UnifiedListTemplate
        @query="search"
        @reset="reset"
        table-key="dcc.publicationFollowup.main"
        :query-model="filters"
        v-model:page="pageNo"
        v-model:limit="pageSize"
        :total="total"
        @pagination="loadPage"
        server-filter
        :server-filter-query="loadPage"
        :columns="listFilterColumns0"
        :show-column-settings="false"
        :column-filter-definitions="[...listColumnFilterDefinitions0, ...allColumnDisplayFilters0]"
      >
        <template #filters>
          <el-form :model="filters" class="management-filters" label-position="left">
            <el-form-item label="文件编号">
              <el-input v-model="filters.fileNumber" clearable />
            </el-form-item>
            <el-form-item label="发布版本">
              <el-input v-model="filters.versionNo" clearable />
            </el-form-item>
            <el-form-item label="批次状态">
              <el-select v-model="filters.batchStatus" clearable>
                <el-option
                  v-for="item in batchStatuses"
                  :key="item"
                  :label="batchStatusLabel(item)"
                  :value="item"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="任务状态">
              <el-select v-model="filters.taskStatus" clearable>
                <el-option
                  v-for="item in taskStatuses"
                  :key="item"
                  :label="impactTaskStatusLabel(item)"
                  :value="item"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="通知状态">
              <el-select v-model="filters.notificationStatus" clearable>
                <el-option
                  v-for="item in notificationStatuses"
                  :key="item"
                  :label="notificationStatusLabel(item)"
                  :value="item"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="负责人">
              <el-select v-model="filters.assigneeUserId" filterable clearable placeholder="请选择负责人">
                <el-option v-for="user in assigneeOptions" :key="user.id" :value="String(user.id)" :label="user.nickname || user.username" />
              </el-select>
              <details class="mt-4px">
                <summary>按账号身份精确筛选</summary>
                <el-input v-model="filters.assigneeUserId" clearable placeholder="输入历史账号身份，可查询停用账号" />
              </details>
            </el-form-item>
          </el-form>
        </template>
        <template #actions>
          <el-button :loading="loading" @click="loadPage">
            <Icon icon="ep:refresh-right" class="mr-5px" />
            刷新
          </el-button>


        </template>
        <template #table="{ resolveRows }">
          <el-alert
            v-if="loadError"
            role="alert"
            type="error"
            :closable="false"
            show-icon
            title="发布后续加载失败"
            :description="loadError"
          />
          <el-alert
            v-if="actionError"
            role="alert"
            type="error"
            :closable="false"
            show-icon
            title="发布后续操作失败"
            :description="actionError"
          />
          <el-table
            stripe
            border
            v-loading="loading"
            :data="resolveRows(rows)"
            empty-text="暂无发布后续记录"
            row-key="id"
          >
            <el-table-column type="expand">
              <template #default="{ row }">
                <div class="expanded-grid">
                  <section>
                    <UnifiedListTemplate
                      table-key="dcc.publicationFollowup.notifications"
                      :rows="row.notificationDeliveries"
                      class="unified-list-template--contained"
                      data-list-viewport="embedded"
                      :columns="listFilterColumns1"
                      :show-column-settings="false"
                      :column-filter-definitions="[...listColumnFilterDefinitions1, ...allColumnDisplayFilters1]"
                    >
                      <template #table="{ rows: detailRows }">
                        <el-table
                          stripe
                          border
                          :data="detailRows"
                          size="small"
                          empty-text="无通知收件人"
                        >
                          <el-table-column label="收件人" min-width="150">
                            <template #default="scope">
                              {{ scope.row.userName || scope.row.userId }}
                            </template>
                          </el-table-column>
                          <el-table-column label="通知状态" width="110">
                            <template #default="scope">
                              {{ notificationStatusLabel(scope.row.status) }}
                            </template>
                          </el-table-column>
                          <el-table-column label="收件原因" min-width="220">
                            <template #default="scope">
                              {{ scope.row.reasonSummaries.join('；') }}
                            </template>
                          </el-table-column>
                          <el-table-column label="错误" min-width="180" prop="lastErrorSummary">
                            <template #default="{ row }">{{ row.lastErrorSummary ? toChineseErrorMessage(row.lastErrorSummary) : '' }}</template>
                          </el-table-column>
                          <el-table-column label="操作" width="90">
                            <template #default="scope">
                              <el-button
                                v-if="scope.row.status === 'PENDING' || scope.row.status === 'FAILED'"
                                link
                                type="primary"
                                :loading="retryingDeliveryId === scope.row.id"
                                :disabled="Boolean(retryingDeliveryId)"
                                @click="retry(scope.row)"
                              >
                                重试
                              </el-button>
                            </template>
                          </el-table-column>
                        </el-table>
                      </template>
                    </UnifiedListTemplate>
                  </section>
                  <section data-testid="dcc-management-publication-timeline">
                    <h2>完整时间线</h2>
                    <PublicationFollowupTimeline :timeline="row.timeline" />
                  </section>
                  <section>
                    <UnifiedListTemplate
                      table-key="dcc.publicationFollowup.impactTasks"
                      :rows="row.impactTasks"
                      class="unified-list-template--contained"
                      data-list-viewport="embedded"
                      :columns="listFilterColumns2"
                      :show-column-settings="false"
                      :column-filter-definitions="[...listColumnFilterDefinitions2, ...allColumnDisplayFilters2]"
                    >
                      <template #table="{ rows: detailRows }">
                        <el-table stripe border :data="detailRows" size="small" empty-text="无需评估">
                          <el-table-column label="相关文件" min-width="180" prop="relatedFileName" />
                          <el-table-column label="方向" width="140">
                            <template #default="scope">
                              {{ scope.row.relationDirections.map(relationDirectionLabel).join(' / ') }}
                            </template>
                          </el-table-column>
                          <el-table-column label="负责人" min-width="130" prop="assigneeUserName" />
                          <el-table-column label="任务状态" width="120">
                            <template #default="scope">
                              {{ impactTaskStatusLabel(scope.row.taskStatus) }}
                            </template>
                          </el-table-column>
                          <el-table-column label="评估结论" min-width="140">
                            <template #default="scope">
                              {{
                                scope.row.decision
                                  ? impactDecisionLabel(scope.row.decision)
                                  : '尚未提交'
                              }}
                            </template>
                          </el-table-column>
                          <el-table-column label="升版跟踪" width="140">
                            <template #default="scope">
                              {{ revisionTrackingStatusLabel(scope.row.revisionTrackingStatus) }}
                            </template>
                          </el-table-column>
                          <el-table-column label="操作" width="110">
                            <template #default="scope">
                              <el-button
                                v-if="scope.row.taskStatus === 'COMPLETED'"
                                link
                                type="primary"
                                :loading="reopeningTaskId === scope.row.id"
                                :disabled="Boolean(reopeningTaskId)"
                                @click="reopenImpact(scope.row)"
                              >
                                重新打开
                              </el-button>
                            </template>
                          </el-table-column>
                        </el-table>
                      </template>
                    </UnifiedListTemplate>
                  </section>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="文件编号" min-width="160" prop="fileNumber" />
            <el-table-column label="文件名称" min-width="220" prop="fileName" />
            <el-table-column label="发布版本" width="110" prop="versionNo" />
            <el-table-column label="批次状态" width="140">
              <template #default="{ row }">{{ batchStatusLabel(row.status) }}</template>
            </el-table-column>
            <el-table-column label="通知" width="100">
              <template #default="{ row }">{{ row.notificationDeliveries.length }}</template>
            </el-table-column>
            <el-table-column label="任务" width="100">
              <template #default="{ row }">{{ row.impactTasks.length }}</template>
            </el-table-column>
            <el-table-column label="操作" width="100">
              <template #default="{ row }">
                <el-button link type="primary" @click="openFile(row.publishedControlledFileId)">
                  文件详情
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </template>
      </UnifiedListTemplate>
</ContentWrap>
  </div>
</template>

<script lang="ts" setup>
import { toChineseErrorMessage } from '@/utils/errorMessage'
import { type ListColumnFilterDefinition } from '@/hooks/web/useListColumnFilter'

import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import { ElMessageBox } from 'element-plus'
import {
  getPublicationFollowupManagementPage,
  reopenImpactTask,
  retryPublicationNotification,
  type DccPublicationFollowupVO,
  type DccPublicationImpactTaskVO,
  type DccPublicationNotificationDeliveryVO
} from '@/api/dcc/controlledFile/publicationFollowup'
import {
  batchStatusLabel,
  impactDecisionLabel,
  impactTaskStatusLabel,
  notificationStatusLabel,
  relationDirectionLabel,
  revisionTrackingStatusLabel
} from '../shared/publicationFollowupPresentation'
import PublicationFollowupTimeline from '../shared/PublicationFollowupTimeline.vue'
import { getSimpleUserList, type UserVO } from '@/api/system/user'

defineOptions({ name: 'DccControlledFilePublicationFollowup' })
const router = useRouter()
const message = useMessage()
const loading = ref(false)
const loadError = ref('')
const actionError = ref('')
const retryingDeliveryId = ref('')
const reopeningTaskId = ref('')
const rows = ref<DccPublicationFollowupVO[]>([])
const assigneeOptions = ref<UserVO[]>([])
const total = ref(0)
const pageNo = ref(1)
const pageSize = ref(10)
const filters = reactive({ get pageNo() { return pageNo.value }, set pageNo(value: number) { pageNo.value = value }, listFilters: '', fileNumber: '', versionNo: '', batchStatus: '', taskStatus: '', notificationStatus: '', assigneeUserId: '' })
const batchStatuses = ['PROCESSING', 'READY', 'PARTIAL_FAILED', 'COMPLETED']
const taskStatuses = ['PENDING', 'UNASSIGNED', 'IN_REVIEW', 'COMPLETED']
const notificationStatuses = ['PENDING', 'SENT', 'FAILED']

const errorText = (error: unknown) => {
  const value = (error as any)?.response?.data?.msg || (error as any)?.message
  return typeof value === 'string' && value.trim() ? value : '无法读取发布后续'
}

const isPositiveLongId = (value: string) => {
  if (!/^[1-9]\d{0,18}$/.test(value)) return false
  return value.length < 19 || value <= '9223372036854775807'
}

let pageSequence=0
const loadPage = async () => {
  const sequence=++pageSequence
  loading.value = true
  loadError.value = ''
  try {
    if (filters.assigneeUserId && !isPositiveLongId(filters.assigneeUserId)) {
      throw new Error('所选负责人身份无效，请重新选择')
    }
    const result = await getPublicationFollowupManagementPage({
      pageNo: pageNo.value, pageSize: pageSize.value, listFilters: filters.listFilters,
      fileNumber: filters.fileNumber || undefined, versionNo: filters.versionNo || undefined,
      batchStatus: filters.batchStatus || undefined, taskStatus: filters.taskStatus || undefined,
      notificationStatus: filters.notificationStatus || undefined,
      assigneeUserId: filters.assigneeUserId || undefined
    })
    if (sequence!==pageSequence) return false
    if (!result || !Array.isArray(result.list) || !Number.isSafeInteger(result.total) || result.total<0) throw new Error('发布后续分页响应无效')
    rows.value = result.list
    total.value = result.total
  } catch (error) {
    if (sequence!==pageSequence) return false
    loadError.value = errorText(error)
    throw error
  } finally {
    if (sequence===pageSequence) loading.value = false
  }
}

const search = () => { pageNo.value = 1; loadPage() }
const reset = () => { Object.assign(filters, { fileNumber: '', versionNo: '', batchStatus: '', taskStatus: '', notificationStatus: '', assigneeUserId: '' }); search() }
const openFile = (id: string) => router.push({ name: 'DccControlledFileDetail', params: { id }, query: { viewer: '1', from: 'followup-management' } })
const isMessageBoxCancel = (error: unknown) =>
  error === 'cancel' || error === 'close' ||
  (Boolean(error) && typeof error === 'object' && ['cancel', 'close'].includes(String((error as any).action)))
const retry = async (delivery: DccPublicationNotificationDeliveryVO) => {
  actionError.value = ''
  retryingDeliveryId.value = delivery.id
  try {
    const prompt = await ElMessageBox.prompt('请填写重试原因', '重试生效通知', {
      confirmButtonText: '重试', cancelButtonText: '取消',
      inputValidator: (value) => Boolean(value?.trim()), inputErrorMessage: '重试原因不能为空'
    })
    await retryPublicationNotification(delivery.id, {
      expectedVersion: delivery.rowVersion, reason: prompt.value.trim()
    })
    message.success('通知重试完成')
    await loadPage()
  } catch (error) {
    if (!isMessageBoxCancel(error)) actionError.value = errorText(error)
  } finally {
    retryingDeliveryId.value = ''
  }
}

const reopenImpact = async (task: DccPublicationImpactTaskVO) => {
  actionError.value = ''
  reopeningTaskId.value = task.id
  try {
    const prompt = await ElMessageBox.prompt('请填写重新打开原因', '重新打开影响评估', {
      confirmButtonText: '重新打开', cancelButtonText: '取消',
      inputValidator: (value) => Boolean(value?.trim()), inputErrorMessage: '重新打开原因不能为空'
    })
    await reopenImpactTask(task.id, { expectedVersion: task.rowVersion, reason: prompt.value.trim() })
    message.success('影响评估已重新打开')
    await loadPage()
  } catch (error) {
    if (!isMessageBoxCancel(error)) actionError.value = errorText(error)
  } finally {
    reopeningTaskId.value = ''
  }
}

onMounted(async () => {
  await loadPage()
  assigneeOptions.value = await getSimpleUserList()
})

const listColumnFilterDefinitions0 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'status',
    label: '批次状态',
    type: 'text',
    getValue: (row) => [batchStatusLabel(row.status)].join(' ')
  },
  {
    key: 'notificationDeliveries',
    label: '通知',
    type: 'text',
    getValue: (row) => [row.notificationDeliveries.length].join(' ')
  },
  {
    key: 'impactTasks',
    label: '任务',
    type: 'text',
    getValue: (row) => [row.impactTasks.length].join(' ')
  }
])

const listColumnFilterDefinitions1 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'status',
    label: '通知状态',
    type: 'text',
    getValue: (row) => [notificationStatusLabel(row.status)].join(' ')
  },
  {
    key: 'reasonSummaries',
    label: '收件原因',
    type: 'text',
    getValue: (row) => [row.reasonSummaries.join('；')].join(' ')
  }
])

const listColumnFilterDefinitions2 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'relationDirections',
    label: '方向',
    type: 'text',
    getValue: (row) => [row.relationDirections.map(relationDirectionLabel).join(' / ')].join(' ')
  },
  {
    key: 'taskStatus',
    label: '任务状态',
    type: 'text',
    getValue: (row) => [impactTaskStatusLabel(row.taskStatus)].join(' ')
  },
  {
    key: 'decision',
    label: '评估结论',
    type: 'text',
    getValue: (row) => [row.decision ? impactDecisionLabel(row.decision) : '尚未提交'].join(' ')
  },
  {
    key: 'revisionTrackingStatus',
    label: '升版跟踪',
    type: 'text',
    getValue: (row) => [revisionTrackingStatusLabel(row.revisionTrackingStatus)].join(' ')
  }
])

const listFilterColumns0 = [
  {
    key: 'fileNumber',
    label: '文件编号',
    visible: true
  },
  {
    key: 'fileName',
    label: '文件名称',
    visible: true
  },
  {
    key: 'versionNo',
    label: '发布版本',
    visible: true
  },
  {
    key: 'status',
    label: '批次状态',
    visible: true
  },
  {
    key: 'notificationDeliveries',
    label: '通知',
    visible: true
  },
  {
    key: 'impactTasks',
    label: '任务',
    visible: true
  }
]

const allColumnDisplayFilters0: ListColumnFilterDefinition[] = [
  {
    key: 'status',
    label: '批次状态',
    type: 'text',
    getValue: (row) => [batchStatusLabel(row.status)].join(' ')
  },
  {
    key: 'notificationDeliveries',
    label: '通知',
    type: 'text',
    getValue: (row) => [row.notificationDeliveries.length].join(' ')
  },
  {
    key: 'impactTasks',
    label: '任务',
    type: 'text',
    getValue: (row) => [row.impactTasks.length].join(' ')
  }
]

const listFilterColumns1 = [
  {
    key: 'userName',
    label: '收件人',
    visible: true
  },
  {
    key: 'status',
    label: '通知状态',
    visible: true
  },
  {
    key: 'reasonSummaries',
    label: '收件原因',
    visible: true
  },
  {
    key: 'lastErrorSummary',
    label: '错误',
    visible: true
  }
]

const allColumnDisplayFilters1: ListColumnFilterDefinition[] = [
  {
    key: 'userName',
    label: '收件人',
    type: 'text',
    getValue: (row) => [row.userName || '收件人姓名未记录'].join(' ')
  },
  {
    key: 'status',
    label: '通知状态',
    type: 'text',
    getValue: (row) => [notificationStatusLabel(row.status)].join(' ')
  },
  {
    key: 'reasonSummaries',
    label: '收件原因',
    type: 'text',
    getValue: (row) => [row.reasonSummaries.join('；')].join(' ')
  }
]

const listFilterColumns2 = [
  {
    key: 'relatedFileName',
    label: '相关文件',
    visible: true
  },
  {
    key: 'relationDirections',
    label: '方向',
    visible: true
  },
  {
    key: 'assigneeUserName',
    label: '负责人',
    visible: true
  },
  {
    key: 'taskStatus',
    label: '任务状态',
    visible: true
  },
  {
    key: 'decision',
    label: '评估结论',
    visible: true
  },
  {
    key: 'revisionTrackingStatus',
    label: '升版跟踪',
    visible: true
  }
]

const allColumnDisplayFilters2: ListColumnFilterDefinition[] = [
  {
    key: 'relationDirections',
    label: '方向',
    type: 'text',
    getValue: (row) => [row.relationDirections.map(relationDirectionLabel).join(' / ')].join(' ')
  },
  {
    key: 'taskStatus',
    label: '任务状态',
    type: 'text',
    getValue: (row) => [impactTaskStatusLabel(row.taskStatus)].join(' ')
  },
  {
    key: 'decision',
    label: '评估结论',
    type: 'text',
    getValue: (row) => [row.decision ? impactDecisionLabel(row.decision) : '尚未提交'].join(' ')
  },
  {
    key: 'revisionTrackingStatus',
    label: '升版跟踪',
    type: 'text',
    getValue: (row) => [revisionTrackingStatusLabel(row.revisionTrackingStatus)].join(' ')
  }
]
</script>

<style scoped>
.followup-management { display: grid; gap: 8px; min-width: 0; font-size: 13px; }
.followup-management :deep(.el-card) { min-width: 0; margin-bottom: 0; border-color: #dbe3e7; border-radius: 6px; }
.management-filters { display: grid; grid-template-columns: repeat(6, minmax(0, 1fr)); gap: 8px; }
.management-filters :deep(.el-form-item) { min-width: 0; margin-bottom: 0; }
.management-filters :deep(.el-form-item__label) { margin-bottom: 4px; font-size: 13px; }
.management-filters :deep(.el-select) { width: 100%; }
.management-filters :deep(.el-input__wrapper),
.management-filters :deep(.el-select__wrapper) { min-height: 34px; }
.filter-actions { display: flex; grid-column: 1 / -1; flex-wrap: wrap; gap: 8px; }
.filter-actions :deep(.el-button) { height: 32px; margin-left: 0; }
.filter-actions :deep(.refresh-action) { margin-left: auto; }
.filter-actions :deep(.el-button--primary) { --el-button-bg-color: #008f86; --el-button-border-color: #008f86; --el-button-hover-bg-color: #159e95; --el-button-hover-border-color: #159e95; }
.followup-management :deep(.el-table) { --el-table-header-bg-color: #f5f8f9; --el-table-border-color: #e6ecef; --el-table-row-hover-bg-color: #f0f8f6; font-size: 13px; }
.followup-management :deep(.el-table__cell) { padding-top: 6px; padding-bottom: 6px; }
.followup-management :deep(.el-table th.el-table__cell) { font-size: 12px; color: #52646e; }
.followup-management :deep(.el-button.is-link) { color: #1677b9; }
.followup-management :deep(.el-alert) { margin-bottom: 8px; }
.expanded-grid { display: grid; grid-template-columns: minmax(0, 1fr) minmax(260px, 30%); gap: 12px 16px; padding: 8px 12px; background: #fbfcfc; }
.expanded-grid > section { min-width: 0; }
.expanded-grid > section:last-child { grid-column: 1 / -1; }
.expanded-grid h2 { margin: 0 0 6px; font-size: 14px; line-height: 22px; }
@media (max-width: 1100px) {
  .management-filters { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .expanded-grid { grid-template-columns: minmax(0, 1fr); }
}
@media (max-width: 768px) {
  .management-filters { grid-template-columns: minmax(0, 1fr); }
  .followup-management :deep(.el-pagination) { flex-wrap: wrap; justify-content: flex-start; gap: 8px; height: auto; }
}
</style>
