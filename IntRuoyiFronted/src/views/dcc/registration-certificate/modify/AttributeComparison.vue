<template>
  <el-table v-if="rows.length" :data="rows" border class="mt-16px">
    <el-table-column prop="label" label="修改属性" width="140" />
    <el-table-column prop="before" label="修改前" />
    <el-table-column prop="after" label="修改后" />
  </el-table>
</template>
<script setup lang="ts">
import { computed } from 'vue'
import { certificateFactLabel, factOptions, formatAttributeValue, isFiling, type CertificateFacts } from '../shared/facts'
import { formatEntrustedEnterpriseNames } from '../shared/state'
const props = defineProps<{ before: any; after: any; facts?: CertificateFacts; submission?: any }>()
const correctedFields = computed(() => {
  const data = props.submission
  const facts = props.facts
  if (!facts || !data?.input) return []
  const filing = isFiling(facts)
  const value = (key: string, raw: unknown) => {
    if (key === 'entrustedEnterprisesJson' && typeof raw === 'string') return formatEntrustedEnterpriseNames(raw, '无')
    return factOptions(key, facts.certificateType).find(option => option.value === raw)?.label ?? formatAttributeValue(raw, key)
  }
  const corrections = (source: Record<string, unknown>, edits?: Record<string, unknown>) =>
    Object.entries(edits ?? {}).filter(([key]) => !['productCompanyId', 'productCompanyName'].includes(key)).map(([key, after]) => ({
      label: filing && key === 'certificateNo' ? '备案编号' : certificateFactLabel({ ...facts, ...data.input.factsChanges }, key),
      before: value(key, source[key]), after: value(key, after)
    }))
  return [
    ...corrections(data.snapshotBefore ?? {}, data.input.snapshotChanges),
    ...corrections(facts, data.input.factsChanges)
  ]
})
const ownership = (value: any, name?: string) => value === false ? '其他' : name || '待确认'
const projects = (value: any) => value?.projectLabels || value?.projectCodes?.join('、') || value?.projectCodeIds?.join('、') || '未填写'
const projectKey = (value: any) => (value?.projectCodeIds ?? []).map(String).sort().join(',')
const products = (value: any) => value?.products?.map((p: any) => `${p.productCode} ${p.productName}`).join('；') || '无系统产品关联'
const rows = computed(() => [
  { label: '数据所属公司', before: props.before?.ownerCompanyName, after: props.after?.ownerCompanyName },
  { label: '产品归属', before: ownership(props.before?.ownProduct, props.facts?.productCompanyName),
    after: ownership(props.after?.ownProduct, props.submission?.input?.factsChanges?.productCompanyName ?? props.facts?.productCompanyName) },
  ...(projectKey(props.before) !== projectKey(props.after)
    ? [{ label: '系统项目代码', before: projects(props.before), after: projects(props.after) }]
    : []),
  { label: '实际项目代码', before: props.before?.projectCode || '未填写', after: props.after?.projectCode || '未填写' },
  { label: '项目绑定产品', before: products(props.before), after: products(props.after) },
  ...correctedFields.value
].filter(row => row.before !== row.after))
</script>
