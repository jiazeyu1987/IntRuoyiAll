<template>
  <div data-internal-submission-list>
    <div class="internal-filters">
      <el-segmented v-model="dateMode" :options="dateModes" aria-label="报工时间" />
      <el-date-picker
        v-if="dateMode === 'month'"
        v-model="month"
        type="month"
        format="YYYY年M月"
        value-format="YYYY-MM"
        placeholder="全部月份"
        :shortcuts="monthShortcuts"
        style="width: 156px"
      />
      <el-date-picker
        v-else-if="dateMode === 'range'"
        v-model="range"
        type="daterange"
        value-format="YYYY-MM-DD"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
        range-separator="至"
        :shortcuts="rangeShortcuts"
        style="width: 268px; flex-grow: 0"
      />
      <el-select
        v-model="employees"
        aria-label="员工"
        placeholder="全部员工"
        multiple filterable clearable collapse-tags collapse-tags-tooltip
        style="width: 215px"
      >
        <el-option v-for="[key, label] in employeeLabels" :key="key" :value="key" :label="label" />
      </el-select>
      <el-select
        v-model="steps"
        aria-label="内部工序"
        placeholder="全部内部工序"
        multiple filterable clearable collapse-tags collapse-tags-tooltip
        style="width: 215px"
      >
        <el-option v-for="name in stepNames" :key="name" :value="name" :label="name" />
      </el-select>
      <el-button @click="resetFilters">重置</el-button>
    </div>
    <div class="internal-filters">
      <el-segmented v-model="view" :options="views" aria-label="统计方式" />
      <div v-if="result && !errorText && !loading" class="internal-totals">
        <span>报工 <b>{{ result.summary.reportCount }}</b> 笔</span>
        <span>计件总量 <b>{{ displayDecimal(result.summary.outputQuantity) }}</b></span>
        <span>成品损耗 <b>{{ displayDecimal(result.summary.lossQuantity) }}</b></span>
      </div>
    </div>
    <el-alert v-if="errorText" type="error" :title="errorText" :closable="false" show-icon />
    <el-table
      v-else-if="view === 'DETAIL'"
      v-loading="loading"
      :data="result?.list"
      row-key="submission.eventId"
      border
    >
      <el-table-column label="报工时间" min-width="132">
        <template #default="{ row }">{{ formatDateTimeValue(row.submission.submittedAt) }}</template>
      </el-table-column>
      <el-table-column label="报工人" prop="submission.signerName" min-width="124" />
      <el-table-column label="内部工序" min-width="151">
        <template #default="{ row: { submission } }">
          {{ submission.sequence }}. {{ submission.name }}<span v-if="submission.lastStep" class="whitespace-nowrap">（末道）</span>
        </template>
      </el-table-column>
      <el-table-column label="报工数量" width="88" align="right">
        <template #default="{ row }">{{ displayDecimal(row.submission.outputQuantity) }}</template>
      </el-table-column>
      <el-table-column label="生产订单号" prop="workOrderCode" min-width="137" />
      <el-table-column label="批次号" prop="batchCode" min-width="103" />
      <el-table-column label="对外工序" prop="processName" min-width="97" />
      <el-table-column label="成品损耗" width="88" align="right">
        <template #default="{ row }">{{ displayDecimal(row.submission.lossQuantity) }}</template>
      </el-table-column>
      <el-table-column label="配件损耗" min-width="172">
        <template #default="{ row: { submission } }">
          <div v-for="loss in submission.inputLosses" :key="loss.materialId">
            {{ loss.materialName }} {{ displayDecimal(loss.quantity) }} {{ loss.unitName }}
          </div>
          <div v-for="reason in submission.inputLossReasons" :key="reason.reasonId">
            {{ reason.reasonName }}
          </div>
        </template>
      </el-table-column>
    </el-table>
    <el-table v-else :key="view" v-loading="loading" :data="result?.groups" border>
      <el-table-column v-if="view === 'DAY' || view === 'MONTH'" :label="view === 'DAY' ? '日期' : '月份'" prop="period" />
      <el-table-column v-if="view === 'EMPLOYEE' || view === 'EMPLOYEE_STEP'" label="员工">
        <template #default="{ row }">{{ employeeLabels.get(row.employeeKey) }}</template>
      </el-table-column>
      <el-table-column v-if="view === 'STEP' || view === 'EMPLOYEE_STEP'" label="内部工序" prop="stepName" />
      <el-table-column label="报工笔数" prop="reportCount" align="right" />
      <el-table-column label="报工数量" align="right">
        <template #default="{ row }">{{ displayDecimal(row.outputQuantity) }}</template>
      </el-table-column>
      <el-table-column label="成品损耗" align="right">
        <template #default="{ row }">{{ displayDecimal(row.lossQuantity) }}</template>
      </el-table-column>
    </el-table>
    <Pagination
      v-show="!errorText"
      v-model:page="pageNo"
      v-model:limit="pageSize"
      :total="result?.total ?? 0"
      storage-key="mes.processPool.teamLeader.internalSubmissions"
    />
  </div>
</template>

<script lang="ts" setup>
import dayjs from 'dayjs'
import { computed, onMounted, ref, watch } from 'vue'
import {
  getTeamLeaderInternalSubmissionPage,
  type InternalSubmissionOption,
  type InternalSubmissionPage,
  type InternalSubmissionView
} from '@/api/mes/pro/processpool/teamLeader'
import { displayDecimal } from '@/utils/decimalDisplay'
import { formatDateTimeValue } from '@/utils/formatTime'

const props = defineProps<{ errorMessage: (error: unknown, message: string) => string }>()
const dateModes = [
  { label: '月份', value: 'month' },
  { label: '日期范围', value: 'range' },
  { label: '今天', value: 'today' }
]
const monthShortcuts = [
  { text: '本月', value: () => new Date() },
  { text: '上月', value: () => dayjs().subtract(1, 'month').toDate() }
]
const rangeShortcuts = [
  { text: '近7天', value: () => [dayjs().subtract(6, 'day').toDate(), new Date()] },
  { text: '近30天', value: () => [dayjs().subtract(29, 'day').toDate(), new Date()] }
]
const views = [
  { label: '明细', value: 'DETAIL' },
  { label: '按员工', value: 'EMPLOYEE' },
  { label: '按工序', value: 'STEP' },
  { label: '员工 × 工序', value: 'EMPLOYEE_STEP' },
  { label: '按日', value: 'DAY' },
  { label: '按月', value: 'MONTH' }
]
const dateMode = ref<'month' | 'range' | 'today'>('month')
const month = ref<string | null>(null)
const range = ref<[string, string] | null>(null)
const employees = ref<string[]>([])
const steps = ref<string[]>([])
const view = ref<InternalSubmissionView>('DETAIL')
const options = ref<InternalSubmissionOption[]>()
const stepNames = computed(() => [...new Set(options.value?.map(item => item.stepName))])
const employeeLabels = computed(() => {
  const labels = new Map<string, string>()
  const names = new Set<string>()
  const duplicates = new Set<string>()
  // 候选按最近报工排序。同一身份改名后仍能筛出以前的记录，明细保留签名时姓名。
  for (const { employeeKey, signerName } of options.value ?? []) {
    if (labels.has(employeeKey)) continue
    labels.set(employeeKey, signerName)
    if (names.has(signerName)) duplicates.add(signerName)
    names.add(signerName)
  }
  for (const [key, name] of labels) {
    if (duplicates.has(name)) {
      const [domain, id] = key.split(':')
      labels.set(key, name + '（' + (domain === 'SYSTEM_USER' ? '用户' : '员工') + id + '）')
    }
  }
  return labels
})

const pageNo = ref(1)
const pageSize = ref(20)
const result = ref<InternalSubmissionPage>()
const loading = ref(false)
const errorText = ref('')
const filters = computed(() => {
  let dates: [string, string] | null = null
  if (dateMode.value === 'month' && month.value) {
    const selected = dayjs(month.value)
    dates = [selected.startOf('month').format('YYYY-MM-DD'), selected.endOf('month').format('YYYY-MM-DD')]
  } else if (dateMode.value === 'range') {
    dates = range.value
  } else if (dateMode.value === 'today') {
    const today = dayjs().format('YYYY-MM-DD')
    dates = [today, today]
  }
  return {
    startDate: dates?.[0],
    endDate: dates?.[1],
    employees: [...employees.value],
    steps: [...steps.value],
    view: view.value
  }
})
const resetFilters = () => {
  dateMode.value = 'month'
  month.value = null
  range.value = null
  employees.value = []
  steps.value = []
  view.value = 'DETAIL'
}
watch(filters, () => { pageNo.value = 1 })

onMounted(() => {
  watch(
    [filters, pageNo, pageSize],
    async ([query, page, size], _, onCleanup) => {
      let current = true
      onCleanup(() => { current = false })
      loading.value = true
      errorText.value = ''
      try {
        const data = await getTeamLeaderInternalSubmissionPage({
          ...query,
          pageNo: page,
          pageSize: size,
          includeOptions: !options.value || query.view === 'EMPLOYEE' || query.view === 'EMPLOYEE_STEP'
        })
        if (!current) return
        if (data.options) options.value = data.options
        result.value = data
      } catch (error) {
        if (current) {
          result.value = undefined
          errorText.value = props.errorMessage(error, '内部计件报工加载失败')
        }
      } finally {
        if (current) loading.value = false
      }
    },
    { immediate: true }
  )
})
</script>

<style scoped>
.internal-filters {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  margin-bottom: 12px;
}

.internal-totals {
  display: flex;
  gap: 20px;
  margin-left: auto;
  color: var(--el-text-color-regular);
  font-size: 14px;
  font-variant-numeric: tabular-nums;
}

.internal-totals b {
  color: var(--el-text-color-primary);
  font-size: 16px;
}
</style>
