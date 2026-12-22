<template>
  <el-collapse v-model="expanded" class="mb-12px">
    <el-collapse-item name="filters" title="分类组合筛选与日期范围">
      <el-form class="filter-form" label-width="var(--filter-label-width)" @submit.prevent="apply">
        <div class="fields">
          <el-form-item v-for="key in visibleFields" :key="key" :label="fieldLabel(key, types, scope)">
            <el-popover
              v-if="key === 'ownerCompanyId'"
              v-model:visible="companyOpen"
              trigger="click"
              width="360"
              @show="openCompany"
            >
              <template #reference
                ><el-button class="company-button">{{
                  filters.ownerCompanyId?.length
                    ? `已选 ${filters.ownerCompanyId.length} 家`
                    : '请选择公司'
                }}</el-button></template
              >
              <el-input
                v-model="companyKeyword"
                placeholder="输入公司名称关键字"
                clearable
                @input="searchCompanies"
                @keydown.enter.stop.prevent="searchCompanies"
              />
              <el-checkbox v-model="onlySelected">只看已选</el-checkbox>
              <el-alert v-if="companyError" :title="companyError" type="error" :closable="false" />
              <div v-loading="companyLoading" class="companies"
                ><el-checkbox-group v-model="companyDraft"
                  ><el-checkbox
                    v-for="company in visibleCompanies"
                    :key="String(company.id)"
                    :value="String(company.id)"
                    >{{ company.name }}</el-checkbox
                  ></el-checkbox-group
                ><el-empty
                  v-if="!companyLoading && !visibleCompanies.length"
                  description="暂无匹配公司"
                  :image-size="40"
              /></div>
              <div class="company-footer"
                ><span>已选 {{ companyDraft.length }} 家</span
                ><el-button @click="companyDraft = []">清空</el-button
                ><el-button @click="companyOpen = false">取消</el-button
                ><el-button type="primary" @click="confirmCompany">确定</el-button></div
              >
            </el-popover>
            <el-select
              v-else-if="key === 'classification'"
              @change="clearInapplicable"
              v-model="filters[key]"
              multiple
              clearable
              collapse-tags
            >
              <el-option-group v-for="type in types" :key="type" :label="typeNames[type]"
                ><el-option
                  v-for="value in classificationOptions(type)"
                  :key="value"
                  :label="value"
                  :value="`${type}|${value}`"
              /></el-option-group>
            </el-select>
            <el-select
              v-else-if="options(key).length"
              v-model="filters[key]"
              multiple
              clearable
              collapse-tags
              @change="key === 'certificateType' && changeTypes()"
              ><el-option
                v-for="option in options(key)"
                :key="String(option.value)"
                :label="option.label"
                :value="String(option.value)"
            /></el-select>
            <el-input
              v-else
              :model-value="filters[key]?.[0] || ''"
              clearable
              placeholder="请输入"
              @keydown.enter.prevent="apply"
              @update:model-value="(value) => setText(key, value)"
            />
          </el-form-item>
        </div>
        <div class="ranges" @keydown.enter.prevent="apply">
          <el-form-item v-for="key in visibleDates" :key="key" :label="labels[key]">
            <div class="range"
              ><el-date-picker
                :model-value="filters[key + 'Start']?.[0]"
                type="date"
                value-format="YYYY-MM-DD"
                placeholder="开始日期"
                @update:model-value="(value) => setText(key + 'Start', value)" /><span>至</span
              ><el-date-picker
                :model-value="filters[key + 'End']?.[0]"
                type="date"
                value-format="YYYY-MM-DD"
                placeholder="结束日期"
                @update:model-value="(value) => setText(key + 'End', value)"
            /></div>
          </el-form-item>
        </div>
        <div class="footer"
          ><span>按字段排序</span
          ><el-select
            v-model="query.sortField"
            clearable
            placeholder="默认：创建时间倒序"
            @change="syncDirection"
            ><el-option
              v-for="key in sortKeys"
              :key="key"
              :value="key"
              :label="fieldLabel(key, types, scope)" /></el-select
          ><el-select v-model="query.sortOrder" :disabled="!query.sortField"
            ><el-option label="升序" value="asc" /><el-option
              label="降序"
              value="desc" /></el-select
          ><el-button type="primary" @click="apply">组合查询</el-button
          ><el-button @click="clear">重置分类、日期与排序</el-button></div
        >
        <el-alert v-if="error" :title="error" type="error" :closable="false" />
      </el-form>
    </el-collapse-item>
  </el-collapse>
  <div class="applied"
    ><span v-if="!appliedTags.length">全部记录</span
    ><el-tag v-for="tag in appliedTags" :key="tag.key" closable @close="remove(tag.key)">{{
      tag.text
    }}</el-tag
    ><span
      >{{
        applied.sortField
          ? `${fieldLabel(applied.sortField, selectedTypes(applied.combinedFilters), listScope(applied.combinedFilters))}${applied.sortOrder === 'asc' ? '升序' : '降序'}`
          : '创建时间倒序'
      }}
      <template v-if="listScope(applied.combinedFilters) !== 'filing'"> · 过期置底</template></span
    ></div
  >
</template>
<script setup lang="ts">
import { computed, reactive, ref, watchSyncEffect } from 'vue'
import { getRegistrationCertificateFilterCompanies } from '@/api/dcc/registrationCertificate'
import { classificationOptions } from '../shared/facts'
import {
  REGISTRATION_CERTIFICATE_STATUS_OPTIONS,
  REGISTRATION_CERTIFICATE_REMINDER_FILTER_OPTIONS
} from '../shared/state'
import {
  listScope,
  applicable,
  dateFields,
  defaultKeys,
  enumOptions,
  fieldLabel,
  filterFields,
  labels,
  selectedTypes,
  typeNames
} from './listModel'
const query = defineModel<any>('query', { required: true })
const props = defineProps<{ applied: any }>()
const emit = defineEmits<{ search: [] }>()
const expanded = ref(['filters']),
  error = ref('')
watchSyncEffect(() => {
  query.value.combinedFilters ??= {}
})
const filters = computed<Record<string, string[]>>(() => query.value.combinedFilters)
const types = computed(() => selectedTypes(filters.value))
const scope = computed(() => listScope(filters.value))
const visibleFields = computed(() => filterFields.filter((key) => applicable(key, types.value, scope.value)))
const visibleDates = computed(() => dateFields.filter((key) => applicable(key, types.value, scope.value)))
const sortKeys = computed(() => [
  ...defaultKeys(types.value, scope.value),
  ...['ownerCompanyName', 'reminder', 'firstObtainedDate'].filter((key) =>
    applicable(key, types.value, scope.value)
  )
])
const options = (key: string) =>
  key === 'status'
    ? REGISTRATION_CERTIFICATE_STATUS_OPTIONS
    : key === 'reminder'
      ? REGISTRATION_CERTIFICATE_REMINDER_FILTER_OPTIONS
      : enumOptions(key)
const setText = (key: string, value: any) => {
  if (value === null || value === undefined || value === '') delete filters.value[key]
  else filters.value[key] = [String(value)]
}
const syncDirection = () => {
  query.value.sortOrder = query.value.sortField ? query.value.sortOrder || 'asc' : undefined
}
const changeTypes = () => {
  delete filters.value.classification
  clearInapplicable()
}
const clearInapplicable = () => {
  for (const key of Object.keys(filters.value)) {
    if (!applicable(key.replace(/(Start|End)$/, ''), types.value, scope.value)) delete filters.value[key]
  }
  if (query.value.sortField && !sortKeys.value.includes(query.value.sortField)) {
    query.value.sortField = undefined
    query.value.sortOrder = undefined
  }
}
const apply = () => {
  error.value = ''
  for (const key of visibleDates.value) {
    const start = filters.value[key + 'Start']?.[0],
      end = filters.value[key + 'End']?.[0]
    if (start && end && start > end) {
      error.value = `${labels[key]}的开始日期不能晚于结束日期`
      return
    }
  }
  for (const [key, values] of Object.entries(filters.value)) {
    filters.value[key] = values.map((v) => v.trim()).filter((v) => v !== '')
    if (!filters.value[key].length) delete filters.value[key]
  }
  if (query.value.sortField && !sortKeys.value.includes(query.value.sortField))
    query.value.sortField = undefined
  syncDirection()
  query.value.pageNo = 1
  emit('search')
}
const clear = () => {
  const size = query.value.pageSize
  for (const key of Object.keys(query.value)) delete query.value[key]
  Object.assign(query.value, { pageNo: 1, pageSize: size, combinedFilters: {} })
  apply()
}
const appliedTags = computed(() =>
  Object.entries(props.applied.combinedFilters ?? {})
    .filter(([, v]) => (v as string[]).length)
    .map(([key, raw]) => {
      const values = raw as string[]
      const base = key.replace(/(Start|End)$/, '')
      return {
        key,
        text: `${fieldLabel(base, selectedTypes(props.applied.combinedFilters), listScope(props.applied.combinedFilters))}${key.endsWith('Start') ? '起始' : key.endsWith('End') ? '截止' : ''}：${key === 'ownerCompanyId' ? `已选 ${values.length} 家` : values.map((value) => (key === 'classification' ? value.replace('|', ' · ') : (options(key).find((o) => String(o.value) === value)?.label ?? value))).join('、')}`
      }
    })
)
const remove = (key: string) => {
  query.value.combinedFilters = JSON.parse(JSON.stringify(props.applied.combinedFilters ?? {}))
  delete filters.value[key]
  if (key === 'certificateType') changeTypes()
  query.value.sortField = props.applied.sortField
  query.value.sortOrder = props.applied.sortOrder
  apply()
}
const companyOpen = ref(false),
  companyKeyword = ref(''),
  onlySelected = ref(false),
  companyDraft = ref<string[]>([]),
  companyLoading = ref(false),
  companyError = ref('')
const companyCache = reactive(new Map<string, { id: number | string; name: string }>()),
  companyResults = ref<string[]>([])
const visibleCompanies = computed(() =>
  (onlySelected.value ? companyDraft.value : companyResults.value)
    .map((id) => companyCache.get(id))
    .filter((v): v is { id: number | string; name: string } => !!v)
    .filter((v) => !onlySelected.value || v.name.includes(companyKeyword.value.trim()))
)
let companyGeneration = 0
const searchCompanies = async () => {
  const generation = ++companyGeneration
  companyLoading.value = true
  companyError.value = ''
  try {
    const rows = await getRegistrationCertificateFilterCompanies(companyKeyword.value)
    if (generation !== companyGeneration) return
    rows.forEach((row) => companyCache.set(String(row.id), row))
    companyResults.value = rows.map((row) => String(row.id))
  } catch (cause) {
    if (generation === companyGeneration) companyError.value = '公司查询失败，请重试'
    throw cause
  } finally {
    if (generation === companyGeneration) companyLoading.value = false
  }
}
const openCompany = () => {
  companyDraft.value = [...(filters.value.ownerCompanyId ?? [])]
  companyKeyword.value = ''
  onlySelected.value = false
  void searchCompanies()
}
const confirmCompany = () => {
  filters.value.ownerCompanyId = [...companyDraft.value]
  companyOpen.value = false
}
</script>
<style scoped>
.filter-form {
  /* “产品名称（中文）”等八字标签需留出右侧间距。 */
  --filter-label-width: 128px;

  container: certificate-filters / inline-size;
}

.filter-form :deep(.el-form-item__label) {
  min-width: max-content;
  white-space: nowrap;
}

.fields,
.ranges {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px 22px;
  margin: 4px 0 16px;
}

.ranges {
  grid-template-columns: repeat(3, minmax(0, 1fr));
  padding-top: 15px;
  border-top: 1px dashed #dfe5ea;
}

.fields :deep(.el-form-item),
.ranges :deep(.el-form-item) {
  min-width: 0;
  margin: 0;
}

.fields :deep(.el-form-item__content),
.ranges :deep(.el-form-item__content) {
  min-width: 0;
}

.fields .el-select,
.company-button {
  width: 100%;
}

.company-button {
  justify-content: flex-start;
}

.range {
  display: flex;
  align-items: center;
  gap: 5px;
  width: 100%;
  min-width: 0;
}

.range :deep(.el-date-editor) {
  width: 0;
  min-width: 0;
  flex: 1;
}

.footer {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.footer > span {
  width: calc(var(--filter-label-width) - 10px);
  text-align: right;
  white-space: nowrap;
}

.footer > .el-select {
  width: 180px;
}

.footer > .el-select:nth-of-type(2) {
  width: 100px;
}

.applied {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  margin-bottom: 10px;
}

.applied > span {
  font-size: 12px;
  color: #84929f;
}

.companies {
  max-height: 230px;
  margin: 8px 0;
  overflow: auto;
}

.companies .el-checkbox {
  display: flex;
  margin: 0;
}

.company-footer {
  display: flex;
  align-items: center;
  gap: 6px;
}

.company-footer > span {
  margin-right: auto;
}

.company-footer .el-button {
  margin: 0;
}

@container certificate-filters (max-width: 1244px) {
  .ranges {
    /* 每组保留标签、两个完整日期和“至”的空间。 */
    grid-template-columns: repeat(auto-fill, minmax(min(100%, 400px), 1fr));
  }
}

@container certificate-filters (max-width: 1120px) {
  .fields {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@container certificate-filters (max-width: 700px) {
  .fields {
    grid-template-columns: minmax(0, 1fr);
  }
}

@container certificate-filters (max-width: 400px) {
  .ranges :deep(.el-form-item) {
    flex-direction: column;
  }

  .ranges :deep(.el-form-item__label) {
    justify-content: flex-start;
  }

  .range :deep(.el-input__wrapper) {
    padding-inline: 6px;
  }
}
</style>
