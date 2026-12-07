<template>
  <ContentWrap class="route-panel">
    <UnifiedListTemplate
      table-key="dcc.controlledFile.routes.main"
      :query-model="queryParams"
      label-width="82px"
      :filter-definitions="routeQuickFilterDefinitions"
      :quick-filter-state="routeQuickFilter.state"
      :selected-filter-definition="routeQuickFilter.selectedDefinition.value"
      :operator-options="routeQuickFilter.operatorOptions.value"
      :columns="routeColumns"
      :column-saving="routeColumnSaving"
      :show-column-reset="false"
      :total="routeTotal"
      v-model:page="queryParams.pageNo"
      v-model:limit="queryParams.pageSize"
      @update:quick-filter-state="routeQuickFilter.updateState"
      @quick-filter-query="routeQuickFilter.applyQuickFilter"
      @column-change="saveRouteColumnConfig"
      @column-reset="resetRouteColumnConfig"
      @pagination="handleRoutePagination"
      server-filter
      :server-filter-query="() => handleQuery(false)"
      :column-filter-definitions="listColumnFilterDefinitions0"
    >
      <template #actions>
        <el-button type="primary" @click="handleCreateRoute">
          <Icon icon="ep:plus" class="mr-5px" />
          新增路线
        </el-button>
      </template>
      <template #table="{ resolveRows, sortColumnAttrs, handleSortChange: handleTemplateSortChange }">
        <el-table
          v-loading="loading"
          data-user-table-column-explicit
          data-user-table-key="dcc.controlledFile.routes.main"
          :data="resolveRows(paginatedRoutes)"
          border
          :stripe="true"
          :show-overflow-tooltip="true"
          empty-text="暂无审批路线"
          @header-dragend="handleRouteHeaderDragend"
          @sort-change="handleTemplateSortChange"
        >
          <el-table-column
            v-if="isRouteColumnVisible('categoryName')"
            label="文件类别"
            prop="categoryName"
            :width="getRouteColumnWidthString('categoryName')"
            :min-width="getRouteColumnMinWidthString('categoryName', 220)"
            v-bind="sortColumnAttrs('categoryName')"
          >
            <template #default="{ row }">
              <div class="route-category">
                <span class="route-category__name">{{ row.categoryName || '未解析类别' }}</span>

              </div>
            </template>
          </el-table-column>
          <el-table-column
            v-if="isRouteColumnVisible('actionType')"
            label="动作类型"
            prop="actionType"
            :width="getRouteColumnWidthString('actionType', 128)"
            v-bind="sortColumnAttrs('actionType')"
          >
            <template #default="{ row }">
              <el-tag effect="plain">{{ formatRouteActionType(row.actionType) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column
            v-if="isRouteColumnVisible('node1')"
            label="节点1"
            prop="node1"
            :width="getRouteColumnWidthString('node1')"
            :min-width="getRouteColumnMinWidthString('node1', 180)"
            v-bind="sortColumnAttrs('node1')"
          >
            <template #default="{ row }">
              <span class="route-node-assignees">{{ formatRouteNodeAssignees(row, 1) }}</span>
            </template>
          </el-table-column>
          <el-table-column
            v-if="isRouteColumnVisible('node2')"
            label="节点2"
            prop="node2"
            :width="getRouteColumnWidthString('node2')"
            :min-width="getRouteColumnMinWidthString('node2', 260)"
            v-bind="sortColumnAttrs('node2')"
          >
            <template #default="{ row }">
              <span class="route-node-assignees">{{ formatRouteNodeAssignees(row, 2) }}</span>
            </template>
          </el-table-column>
          <el-table-column
            v-if="isRouteColumnVisible('node3')"
            label="节点3"
            prop="node3"
            :width="getRouteColumnWidthString('node3')"
            :min-width="getRouteColumnMinWidthString('node3', 220)"
            v-bind="sortColumnAttrs('node3')"
          >
            <template #default="{ row }">
              <span class="route-node-assignees">{{ formatRouteNodeAssignees(row, 3) }}</span>
            </template>
          </el-table-column>
          <el-table-column
            v-if="isRouteColumnVisible('node4')"
            label="节点4"
            prop="node4"
            :width="getRouteColumnWidthString('node4')"
            :min-width="getRouteColumnMinWidthString('node4', 180)"
            v-bind="sortColumnAttrs('node4')"
          >
            <template #default="{ row }">
              <span class="route-node-assignees">{{ formatRouteNodeAssignees(row, 4) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" align="center" width="128" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="handleEditRoute(row)">修改</el-button>
              <el-button link type="danger" @click="handleDeleteRoute(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </template>
    </UnifiedListTemplate>
  </ContentWrap>

  <ContentWrap v-if="queryParams.categoryId" class="route-panel route-panel--preview">
    <h2 class="route-preview-title">派生预览</h2>
    <el-alert
      v-if="routePreviewError"
      class="mb-12px"
      :title="routePreviewError"
      type="error"
      :closable="false"
    />
    <UnifiedListTemplate
      table-key="dcc.controlledFile.routes.preview"
      :query-model="previewQueryParams"
      :filter-definitions="routePreviewQuickFilterDefinitions"
      :quick-filter-state="routePreviewQuickFilterState"
      :selected-filter-definition="undefined"
      :operator-options="[]"
      :columns="routePreviewColumns"
      :column-saving="routePreviewColumnSaving"
      :show-query-form="true"
      :total="routePreviewTotal"
      v-model:page="previewQueryParams.pageNo"
      v-model:limit="previewQueryParams.pageSize"
      @column-change="saveRoutePreviewColumnConfig"
      @column-reset="resetRoutePreviewColumnConfig"
      @pagination="handleRoutePreviewPagination"
      :filter-rows="previewRows"
      :column-filter-definitions="listColumnFilterDefinitions1"
    >
      <template #table="{ resolveRows, sortColumnAttrs, handleSortChange: handleTemplateSortChange }">
        <el-table
          data-user-table-column-explicit
          data-user-table-key="dcc.controlledFile.routes.preview"
          :data="resolveRows(paginatedPreviewRows)"
          border
          :stripe="true"
          :show-overflow-tooltip="true"
          empty-text="当前尚未生成可用预览"
          @header-dragend="handleRoutePreviewHeaderDragend"
          @sort-change="handleTemplateSortChange"
        >
          <el-table-column
            v-if="isRoutePreviewColumnVisible('stageNo')"
            label="阶段号"
            align="center"
            prop="stageNo"
            :width="getRoutePreviewColumnWidthString('stageNo', 90)"
            v-bind="sortColumnAttrs('stageNo')"
          />
          <el-table-column
            v-if="isRoutePreviewColumnVisible('stageName')"
            label="阶段名称"
            prop="stageName"
            :width="getRoutePreviewColumnWidthString('stageName')"
            :min-width="getRoutePreviewColumnMinWidthString('stageName', 180)"
            v-bind="sortColumnAttrs('stageName')"
          />
          <el-table-column
            v-if="isRoutePreviewColumnVisible('approvalMode')"
            label="审批方式"
            prop="approvalMode"
            :width="getRoutePreviewColumnWidthString('approvalMode', 120)"
            v-bind="sortColumnAttrs('approvalMode')"
          >
            <template #default="{ row }">
              {{ getOptionLabel(ROUTE_PREVIEW_MODE_OPTIONS, row.approvalMode) }}
            </template>
          </el-table-column>
          <el-table-column
            v-if="isRoutePreviewColumnVisible('candidateSourceIds')"
            label="候选集合"
            prop="candidateSourceIds"
            :width="getRoutePreviewColumnWidthString('candidateSourceIds')"
            :min-width="getRoutePreviewColumnMinWidthString('candidateSourceIds', 280)"
            v-bind="sortColumnAttrs('candidateSourceIds')"
          >
            <template #default="{ row }">
              {{ resolvePreviewCandidateNames(row) }}
            </template>
          </el-table-column>
          <el-table-column
            v-if="isRoutePreviewColumnVisible('resolvedUserIds')"
            label="解析审批人"
            prop="resolvedUserIds"
            :width="getRoutePreviewColumnWidthString('resolvedUserIds')"
            :min-width="getRoutePreviewColumnMinWidthString('resolvedUserIds', 300)"
            v-bind="sortColumnAttrs('resolvedUserIds')"
          >
            <template #default="{ row }">
              {{ resolveUserNames(row.resolvedUserIds) }}
            </template>
          </el-table-column>
        </el-table>
      </template>
    </UnifiedListTemplate>
  </ContentWrap>
  <RouteForm ref="routeFormRef" @success="handleRouteFormSuccess" />
</template>

<script lang="ts" setup>
import { toChineseErrorMessage } from '@/utils/errorMessage'

import { type ListColumnFilterDefinition } from '@/hooks/web/useListColumnFilter'

import {
  deleteApprovalRoute,
  getApprovalRoutePage,
  previewApprovalRoute,
  type ControlledFileApprovalRouteActionType,
  type ControlledFileApprovalRouteNodeVO,
  type ControlledFileApprovalRoutePreviewVO,
  type ControlledFileApprovalRouteVO
} from '@/api/dcc/controlledFile/approvalRoutes'
import {
  getApprovalPositionList,
  type ControlledFileApprovalPositionVO
} from '@/api/dcc/controlledFile/approvalPositions'
import {
  getFileCategoryList,
  type ControlledFileCategoryVO
} from '@/api/dcc/controlledFile/fileCategories'
import { getSimpleDeptList, type DeptVO } from '@/api/system/dept'
import { getSimpleUserList, type UserVO } from '@/api/system/user'
import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import { useUserTableColumns, type UserTableColumnDefinition } from '@/hooks/web/useUserTableColumns'
import {
  useTableQuickFilter,
  type TableQuickFilterDefinition
} from '@/hooks/web/useTableQuickFilter'
import { ROUTE_ACTION_TYPE_OPTIONS, ROUTE_PREVIEW_MODE_OPTIONS, getOptionLabel } from '../shared/options'
import { formatDccSimpleUserLabel, resolveDccPositionName } from '../shared/utils'
import RouteForm from './components/RouteForm.vue'

defineOptions({ name: 'DccControlledFileRoutes' })

const message = useMessage()
const loading = ref(false)
const previewLoading = ref(false)
const routeSubjectLookupsLoaded = ref(false)
const categories = ref<ControlledFileCategoryVO[]>([])
const positions = ref<ControlledFileApprovalPositionVO[]>([])
const users = ref<UserVO[]>([])
const departments = ref<DeptVO[]>([])
const routes = ref<ControlledFileApprovalRouteVO[]>([])
const previewRows = ref<ControlledFileApprovalRoutePreviewVO[]>([])
const routePreviewError = ref('')
const routeTotal = ref(0)
const routeFormRef = ref<InstanceType<typeof RouteForm>>()

const queryParams = reactive<{
  pageNo: number
  pageSize: number
  listFilters?: string
  categoryId?: number
  actionType?: ControlledFileApprovalRouteActionType
}>({
  pageNo: 1,
  pageSize: 10,
  categoryId: undefined
})

const routeDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'categoryName', label: '文件类别', minWidth: 220 },
  { key: 'actionType', label: '动作类型', width: 128 },
  { key: 'node1', label: '节点1', minWidth: 180 },
  { key: 'node2', label: '节点2', minWidth: 260 },
  { key: 'node3', label: '节点3', minWidth: 220 },
  { key: 'node4', label: '节点4', minWidth: 180 }
]

const routePreviewDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'stageNo', label: '阶段号', width: 90 },
  { key: 'stageName', label: '阶段名称', minWidth: 180 },
  { key: 'approvalMode', label: '审批方式', width: 120 },
  { key: 'candidateSourceIds', label: '岗位集合', minWidth: 280 },
  { key: 'resolvedUserIds', label: '解析审批人', minWidth: 300 }
]

const {
  saving: routeColumnSaving,
  columns: routeColumns,
  isColumnVisible: isRouteColumnVisible,
  getColumnWidthString: getRouteColumnWidthString,
  getColumnMinWidthString: getRouteColumnMinWidthString,
  handleHeaderDragend: handleRouteHeaderDragend,
  saveConfig: saveRouteColumnConfig,
  resetConfig: resetRouteColumnConfig
} = useUserTableColumns('dcc.controlledFile.routes.main', routeDefaultColumns)

const {
  saving: routePreviewColumnSaving,
  columns: routePreviewColumns,
  isColumnVisible: isRoutePreviewColumnVisible,
  getColumnWidthString: getRoutePreviewColumnWidthString,
  getColumnMinWidthString: getRoutePreviewColumnMinWidthString,
  handleHeaderDragend: handleRoutePreviewHeaderDragend,
  saveConfig: saveRoutePreviewColumnConfig,
  resetConfig: resetRoutePreviewColumnConfig
} = useUserTableColumns('dcc.controlledFile.routes.preview', routePreviewDefaultColumns)

const categoryOptions = computed(() =>
  categories.value.filter(
    (item): item is ControlledFileCategoryVO & { id: number } =>
      item.active && item.id !== undefined
  )
)
const activePositions = computed(() => positions.value.filter((item) => item.active))

const routeQuickFilterDefinitions = computed<TableQuickFilterDefinition[]>(() => [
  {
    key: 'categoryId',
    label: '文件类别',
    type: 'select',
    queryParamKey: 'categoryId',
    options: categoryOptions.value.map((item) => ({
      label: item.name || '类别名称未记录',
      value: item.id
    })),
    placeholder: '请选择文件类别'
  },
  {
    key: 'actionType',
    label: '动作类型',
    type: 'select',
    queryParamKey: 'actionType',
    options: ROUTE_ACTION_TYPE_OPTIONS,
    placeholder: '请选择动作类型'
  }
])

const routePreviewQuickFilterDefinitions: TableQuickFilterDefinition[] = []
const routePreviewQuickFilterState = reactive({})
const previewQueryParams = reactive({
  pageNo: 1,
  pageSize: 10
})

const paginatedRoutes = computed(() => routes.value)

const routePreviewTotal = computed(() => previewRows.value.length)
const paginatedPreviewRows = computed(() => {
  const start = (previewQueryParams.pageNo - 1) * previewQueryParams.pageSize
  return previewRows.value.slice(start, start + previewQueryParams.pageSize)
})

const loadInitialCategoryOptions = async () => {
  categories.value = await getFileCategoryList()
}

const loadRouteSubjectLookups = async () => {
  if (routeSubjectLookupsLoaded.value) {
    return
  }
  const [positionList, userList, departmentList] = await Promise.all([
    getApprovalPositionList(),
    getSimpleUserList(),
    getSimpleDeptList()
  ])
  positions.value = positionList
  users.value = userList
  departments.value = departmentList
  routeSubjectLookupsLoaded.value = true
}

let routeQuerySequence=0
const handleQuery = async (resetPage = true) => {
  const sequence=++routeQuerySequence
  if (resetPage) {
    queryParams.pageNo = 1
  }
  loading.value = true
  try {
    await loadRouteSubjectLookups()
    const pageResult = await getApprovalRoutePage({...queryParams})
    if (sequence!==routeQuerySequence) return false
    if (!pageResult || !Array.isArray(pageResult.list) || !Number.isSafeInteger(pageResult.total) || pageResult.total<0) throw new Error('审批路径分页响应无效')
    routes.value = pageResult.list
    routeTotal.value = pageResult.total
    if (!queryParams.categoryId) {
      previewRows.value = []
      routePreviewError.value = ''
      return
    }
    await handlePreview()
  } finally {
    if (sequence===routeQuerySequence) loading.value = false
  }
}

const handleRoutePagination = () => {
  handleQuery(false)
}

const handleRoutePreviewPagination = () => {}

const handleRouteFormSuccess = async () => {
  await handleQuery(false)
}

const resolveSelectedCategory = () =>
  queryParams.categoryId
    ? categoryOptions.value.find((item) => item.id === queryParams.categoryId)
    : undefined

const resolveRouteCategory = (row: ControlledFileApprovalRouteVO) => {
  if (!row.categoryId) {
    return undefined
  }
  return categories.value.find((item) => item.id === row.categoryId)
}

const handleCreateRoute = async () => {
  await loadRouteSubjectLookups()
  routeFormRef.value?.open({
    category: resolveSelectedCategory(),
    categories: categoryOptions.value,
    users: users.value,
    positions: activePositions.value,
    departments: departments.value
  })
}

const handleEditRoute = async (row: ControlledFileApprovalRouteVO) => {
  await loadRouteSubjectLookups()
  const category = resolveRouteCategory(row)
  if (!category?.id) {
    message.error('缺少文件类别，无法修改路线')
    return
  }
  routeFormRef.value?.open({
    category: category,
    categories: categoryOptions.value,
    route: row,
    users: users.value,
    positions: activePositions.value,
    departments: departments.value
  })
}

const handleDeleteRoute = async (row: ControlledFileApprovalRouteVO) => {
  if (!row.id) {
    message.error('缺少路线版本，无法删除')
    return
  }
  try {
    await message.delConfirm()
  } catch (confirmError) {
    return
  }
  await deleteApprovalRoute(row.id)
  message.success('删除成功')
  await handleQuery(false)
}

const handlePreview = async () => {
  if (!queryParams.categoryId || routes.value.length === 0) {
    previewRows.value = []
    routePreviewError.value = ''
    return
  }
  previewLoading.value = true
  routePreviewError.value = ''
  try {
    await loadRouteSubjectLookups()
    previewRows.value = await previewApprovalRoute({
      categoryId: queryParams.categoryId,
      actionType: queryParams.actionType
    })
    previewQueryParams.pageNo = 1
  } catch (error) {
    previewRows.value = []
    previewQueryParams.pageNo = 1
    routePreviewError.value = resolveErrorMessage(
      error,
      '派生预览失败，请检查文控岗位、会签岗位、批准岗位及其分配。'
    )
  } finally {
    previewLoading.value = false
  }
}

const routeQuickFilter = useTableQuickFilter(
  'dcc.controlledFile.routes.main',
  routeQuickFilterDefinitions,
  queryParams,
  handleQuery
)

const normalizeRouteNodeText = (value?: string | number | null) => {
  if (value === undefined || value === null) {
    return ''
  }
  return String(value).trim()
}

const TECHNICAL_ROUTE_NODE_LABEL_PATTERN = /^(?:审批角色#\d+|[a-z]+(?:-[a-z0-9]+)+)$/i

const isRouteNodeTechnicalLabel = (value: string) =>
  TECHNICAL_ROUTE_NODE_LABEL_PATTERN.test(value.trim())

const getRouteNodeCandidateIds = (node: ControlledFileApprovalRouteNodeVO) => {
  if (node.candidateSourceIds?.length) {
    return node.candidateSourceIds
  }
  return node.candidateSourceId ? [node.candidateSourceId] : []
}

const resolveRouteNodeUserName = (userId: number) => {
  const user = users.value.find((candidate) => candidate.id === userId)
  return user ? formatDccSimpleUserLabel(user) : '用户姓名未记录'
}

const resolveRouteNodePositionName = (positionId: number) => {
  const positionName = resolveDccPositionName(positionId, positions.value)
  return isRouteNodeTechnicalLabel(positionName) ? '审批角色名称未记录' : positionName
}

const resolveRouteNodePositionNames = (node: ControlledFileApprovalRouteNodeVO) => {
  const positionNames = getRouteNodeCandidateIds(node)
    .map(resolveRouteNodePositionName)
    .filter(Boolean)
  return positionNames.join('、')
}

const formatRouteActionType = (actionType?: string | null) =>
  getOptionLabel(ROUTE_ACTION_TYPE_OPTIONS, actionType || 'LEGACY')

const resolveRouteNodeDepartmentNames = (node: ControlledFileApprovalRouteNodeVO) =>
  getRouteNodeCandidateIds(node)
    .map((id) => departments.value.find((department) => department.id === id)?.name || '部门名称未记录')
    .join('、')

const formatRouteNodeSubject = (node: ControlledFileApprovalRouteNodeVO) => {
  if (node.candidateSourceType === 'POSITION') {
    const positionNames = resolveRouteNodePositionNames(node)
    if (positionNames) {
      return positionNames
    }
  }
  const explicitLabel =
    normalizeRouteNodeText(node.subjectLabel) ||
    normalizeRouteNodeText(node.subjectName) ||
    normalizeRouteNodeText(node.subjectDepartmentPath)
  if (explicitLabel && !isRouteNodeTechnicalLabel(explicitLabel)) {
    return explicitLabel
  }
  const candidateIds = getRouteNodeCandidateIds(node)
  if (!candidateIds.length) {
    return '-'
  }
  if (node.candidateSourceType === 'USER') {
    return candidateIds.map(resolveRouteNodeUserName).join('、')
  }
  if (node.candidateSourceType === 'DEPT') {
    return resolveRouteNodeDepartmentNames(node)
  }
  if (node.candidateSourceType === 'POSITION') {
    return '-'
  }
  return '未能识别候选人来源类型，请联系管理员核对'
}

const formatRouteNodeAssignees = (row: ControlledFileApprovalRouteVO, stageNo: number) => {
  const stageNodes =
    row.nodes?.filter((node) => node.stageNo === stageNo).sort(
      (left, right) =>
        (left.stageOrder ?? left.stageNo) - (right.stageOrder ?? right.stageNo) ||
        left.sort - right.sort
    ) ?? []
  const subjects = [...new Map(stageNodes.map((node) => {
    const label = formatRouteNodeSubject(node)
    const candidateIds = getRouteNodeCandidateIds(node)
    const key = candidateIds.length
      ? JSON.stringify([node.candidateSourceType, candidateIds, node.subjectType, node.subjectId, node.subjectLabel, node.subjectName, node.subjectDepartmentPath])
      : label
    return [key, label] as const
  }).filter(([, label]) => Boolean(label))).values()]
  return subjects.length ? subjects.join('、') : '-'
}

const resolvePositionNames = (ids: number[]) => {
  if (!ids?.length) {
    return '-'
  }
  return ids.map(resolveRouteNodePositionName).join(' / ')
}

const resolveDepartmentNames = (ids: number[]) => {
  if (!ids?.length) {
    return '-'
  }
  return ids
    .map((id) => departments.value.find((department) => department.id === id)?.name || '部门名称未记录')
    .join(' / ')
}

const resolvePreviewCandidateNames = (row: ControlledFileApprovalRoutePreviewVO) => {
  if (row.candidateSourceType === 'USER') {
    return resolveUserNames(row.candidateSourceIds)
  }
  if (row.candidateSourceType === 'DEPT') {
    return resolveDepartmentNames(row.candidateSourceIds)
  }
  return resolvePositionNames(row.candidateSourceIds)
}

const resolveUserNames = (userIds: number[]) => {
  if (!userIds?.length) {
    return '-'
  }
  return userIds
    .map((id) => {
      const user = users.value.find((candidate) => candidate.id === id)
      return user ? formatDccSimpleUserLabel(user) : '用户姓名未记录'
    })
    .join(' / ')
}

const resolveErrorMessage = (error: unknown, defaultMessage: string) => {
  if (error instanceof Error && error.message && error.message !== 'error') {
    return toChineseErrorMessage(error.message)
  }
  if (typeof error === 'string' && error && error !== 'error') {
    return toChineseErrorMessage(error)
  }
  return defaultMessage
}

onMounted(async () => {
  await loadInitialCategoryOptions()
  await handleQuery()
})

const listColumnFilterDefinitions0 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'categoryName',
    label: '文件类别',
    type: 'text',
    getValue: (row) => [row.categoryName || '未解析类别', row.categoryId || '-'].join(' ')
  },
  {
    key: 'actionType',
    label: '动作类型',
    type: 'text',
    getValue: (row) => [formatRouteActionType(row.actionType)].join(' ')
  },
  {
    key: 'node1',
    label: '节点1',
    type: 'text',
    getValue: (row) => [formatRouteNodeAssignees(row, 1)].join(' ')
  },
  {
    key: 'node2',
    label: '节点2',
    type: 'text',
    getValue: (row) => [formatRouteNodeAssignees(row, 2)].join(' ')
  },
  {
    key: 'node3',
    label: '节点3',
    type: 'text',
    getValue: (row) => [formatRouteNodeAssignees(row, 3)].join(' ')
  },
  {
    key: 'node4',
    label: '节点4',
    type: 'text',
    getValue: (row) => [formatRouteNodeAssignees(row, 4)].join(' ')
  }
])

const listColumnFilterDefinitions1 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'approvalMode',
    label: '审批方式',
    type: 'text',
    getValue: (row) => [getOptionLabel(ROUTE_PREVIEW_MODE_OPTIONS, row.approvalMode)].join(' ')
  },
  {
    key: 'candidateSourceIds',
    label: '候选集合',
    type: 'text',
    getValue: (row) => [resolvePreviewCandidateNames(row)].join(' ')
  },
  {
    key: 'resolvedUserIds',
    label: '解析审批人',
    type: 'text',
    getValue: (row) => [resolveUserNames(row.resolvedUserIds)].join(' ')
  }
])
</script>

<style scoped>
.route-panel {
  min-width: 0;
  margin-bottom: 8px;
  border-color: #dbe3e7;
  border-radius: 6px;
  --el-color-primary: #008f86;
}

.route-panel :deep(.unified-list-template__query-form) {
  margin-bottom: 0;
  padding-bottom: 8px;
  gap: 8px;
}

.route-panel :deep(.unified-list-template__query-form .el-form-item) {
  margin-bottom: 0;
}

.route-panel :deep(.unified-list-template__toolbar) {
  gap: 8px;
}

.route-panel :deep(.unified-list-template__toolbar-actions),
.route-panel :deep(.unified-list-template__toolbar-actions .el-form-item__content),
.route-panel :deep(.unified-list-template__toolbar) {
  width: 100%;
}

.route-panel :deep(.unified-list-template__toolbar-actions) {
  margin-left: 0;
}

.route-panel :deep(.unified-list-template__column-settings) {
  margin-left: auto;
}

.route-panel :deep(.el-button:not(.is-link)) {
  height: 32px;
  border-radius: 5px;
}

.route-panel :deep(.el-table) {
  --el-table-border-color: #e5ecef;
  --el-table-header-bg-color: #f5f8f9;
  --el-table-header-text-color: #52646e;
  --el-table-row-hover-bg-color: #f0f8f7;
  font-size: 13px;
}

.route-panel :deep(.el-table th.el-table__cell) {
  height: 38px;
  padding: 6px 0;
  font-size: 12px;
  font-weight: 600;
}

.route-panel :deep(.el-table td.el-table__cell) {
  padding: 5px 0;
}

.route-panel :deep(.el-table .cell) {
  line-height: 20px;
}

.route-panel :deep(.el-pagination) {
  float: none;
  justify-content: flex-end;
  flex-wrap: wrap;
  gap: 8px;
  margin: 8px 0 0;
}

.route-preview-title {
  margin: 0 0 8px;
  font-size: 14px;
  font-weight: 600;
}

@media (max-width: 700px) {
  .route-panel :deep(.unified-list-template__toolbar) {
    flex-wrap: wrap;
    justify-content: flex-start;
  }

  .route-panel :deep(.el-pagination) {
    justify-content: flex-start;
  }

  .route-panel :deep(.el-pagination > *) {
    margin-left: 0;
  }
}

.route-category {
  display: grid;
  gap: 2px;
  min-width: 0;
}

.route-category__meta {
  color: #4b5563;
  font-size: 12px;
  line-height: 18px;
}

.route-category__name {
  color: #172033;
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.route-node-assignees {
  color: #263247;
  line-height: 20px;
}
</style>
