<template>
  <el-table :data="rows" border class="mt-16px">
    <el-table-column prop="label" label="修改属性" width="140" />
    <el-table-column prop="before" label="修改前" />
    <el-table-column prop="after" label="修改后" />
  </el-table>
</template>
<script setup lang="ts">
import { computed } from 'vue'
import type { CertificateFacts } from '../shared/facts'
const props = defineProps<{ before: any; after: any; filingFacts?: CertificateFacts; submission?: any }>()
const correctedFields = computed(() => {
  const data = props.submission
  if (!props.filingFacts || !data?.input) return []
  const { factsChanges, snapshotChanges } = data.input
  const fields = [
    { label: '产品名称', before: data.snapshotBefore?.productName, after: snapshotChanges?.productName },
    { label: '备案编号', before: props.filingFacts.certificateNo, after: factsChanges?.certificateNo },
    { label: '批准日期', before: props.filingFacts.approvalDate, after: factsChanges?.approvalDate }
  ]
  return fields.filter(row => row.after !== undefined)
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
