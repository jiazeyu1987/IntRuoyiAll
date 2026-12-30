<template>
  <el-select :id="id" aria-label="产品归属" placeholder="请选择产品归属"
    :model-value="facts.ownProduct === false ? 'other' : facts.productCompanyId == null ? undefined : String(facts.productCompanyId)"
    :disabled="disabled" filterable remote :remote-method="search" :loading="loading"
    @visible-change="open" @change="choose">
    <el-option v-for="company in rows" :key="company.id" :label="company.name" :value="String(company.id)" />
    <el-option label="其他" value="other" />
  </el-select>
  <small v-if="error" role="alert">{{ error }}</small>
</template>

<script setup lang="ts">
import type { CertificateFacts } from './facts'
type Company = { id: number | string; name: string }
const props = defineProps<{
  id: string
  facts: CertificateFacts
  disabled?: boolean
  load: (keyword: string) => Promise<Company[]>
}>()
const emit = defineEmits<{ (e: 'change', company: Company | null): void }>()
const options = ref<Company[]>([])
const loading = ref(false)
const error = ref('')
let revision = 0
const rows = computed(() => {
  const { productCompanyId: id, productCompanyName: name } = props.facts
  return id != null && name && !options.value.some(c => String(c.id) === String(id))
    ? [{ id, name }, ...options.value] : options.value
})
const search = async (keyword: string) => {
  const current = ++revision
  loading.value = true
  error.value = ''
  try {
    const found = await props.load(keyword)
    if (current === revision) options.value = found
  } catch (cause) {
    if (current === revision) {
      options.value = []
      error.value = cause instanceof Error ? cause.message : '产品归属公司加载失败'
    }
  } finally {
    if (current === revision) loading.value = false
  }
}
const open = (visible: boolean) => {
  if (visible) void search('')
}
const choose = (value: string) => {
  if (value === 'other') return emit('change', null)
  const company = rows.value.find(c => String(c.id) === value)
  if (company) emit('change', company)
}
</script>
