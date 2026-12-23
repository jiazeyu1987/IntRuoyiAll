<template>
  <el-table :data="rows" border class="mt-16px">
    <el-table-column prop="label" label="修改属性" width="140" />
    <el-table-column prop="before" label="修改前" />
    <el-table-column prop="after" label="修改后" />
  </el-table>
</template>
<script setup lang="ts">
import { computed } from 'vue'
import { factLabels, factOptions, formatAttributeValue, isFiling, type CertificateFacts } from '../shared/facts'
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
    Object.entries(edits ?? {}).map(([key, after]) => ({
      label: filing && key === 'certificateNo' ? '备案编号' : filing && key === 'productName' ? '产品名称' : factLabels[key] || key,
      before: value(key, source[key]), after: value(key, after)
    }))
  return [
    ...corrections(data.snapshotBefore ?? {}, data.input.snapshotChanges),
    ...corrections(facts, data.input.factsChanges)
  ]
})
const ownership = (value: any) => value === true ? '瑛泰产品' : value === false ? '其他产品' : '未填写'
const projects = (value: any) => value?.ownProduct || value?.projectCodeIds?.length ? (value.projectLabels || value.projectCodes?.join('、') || value.projectCodeIds?.join('、') || '未关联') : (value?.projectCode || '未填写')
const products = (value: any) => value?.products?.map((p: any) => `${p.productCode} ${p.productName}`).join('；') || '无系统产品关联'
const rows = computed(() => [
  { label: '数据所属公司', before: props.before?.ownerCompanyName, after: props.after?.ownerCompanyName },
  { label: '产品归属', before: ownership(props.before?.ownProduct), after: ownership(props.after?.ownProduct) },
  { label: '项目代码', before: projects(props.before), after: projects(props.after) },
  { label: '关联产品', before: products(props.before), after: products(props.after) },
  ...correctedFields.value
])
</script>
