<template>
  <el-alert title="ERP 物料按编码对账：核对名称、规格及重复记录。含本地建档物料；金蝶未找到不代表应删除。只可补本地缺失的编码。" type="info" :closable="false" />
  <el-input v-model="codes" type="textarea" placeholder="留空核对全部物料；也可每行输入一个编码，最多 100 个" :disabled="busy" @input="report = undefined" />
  <el-button v-hasPermi="['erp:data-config:operate']" :loading="busy" @click="check">开始对账</el-button>
  <el-button v-if="report" :disabled="busy || !selected.length || selected.length > 100" @click="fill(selected)">补所选缺失项（最多 100 个）</el-button>
  <el-checkbox v-if="report" v-model="differences" @change="page = 1">只显示差异</el-checkbox>
  <el-table v-if="report" :data="visibleRows.slice((page-1)*100,page*100)" v-loading="busy" @selection-change="onSelection">
    <el-table-column type="selection" :selectable="canFill" />
    <el-table-column prop="key" label="物料编码" />
    <el-table-column prop="sourceCount" label="金蝶条数" />
    <el-table-column prop="localCount" label="本地条数" />
    <el-table-column label="结果"><template #default="{ row }">{{ labels[row.status] }} {{ row.fields.join('、') }}</template></el-table-column>
    <el-table-column label="操作"><template #default="{ row }"><el-button v-if="row.status === 'LOCAL_MISSING'" :disabled="busy" @click="fill([row.key])">补此编码</el-button></template></el-table-column>
  </el-table>
  <el-pagination v-if="report" v-model:current-page="page" :total="visibleRows.length" :page-size="100" layout="total, prev, pager, next" />
</template>
<script setup lang="ts">
import { reconcileMaterial, type MaterialReport } from '@/api/erp/sync/reconcile'
const page = ref(1)
const selected = ref<string[]>([])
const differences = ref(true)
const canFill = (row: MaterialReport["rows"][number]) => row.status === "LOCAL_MISSING"
const onSelection = (rows: MaterialReport["rows"]) => { selected.value = rows.map(r => r.key) }
const visibleRows = computed(() => (report.value?.rows ?? []).filter(r => !differences.value || r.status !== "MATCH"))
const codes = ref('')
const busy = ref(false)
const report = ref<MaterialReport>()
const labels: Record<string,string> = { MATCH:'一致', LOCAL_MISSING:'本地缺少', SOURCE_MISSING:'金蝶未找到', DUPLICATE:'编码重复', DIFFERENT:'字段差异' }
const check = async () => {
  page.value = 1
  selected.value = []
  report.value = undefined
  busy.value = true
  try { report.value = await reconcileMaterial(codes.value.split(/\r?\n/).filter(Boolean)) }
  finally { busy.value = false }
}
const fill = async (keys: string[]) => {
  if (!report.value) return
  busy.value = true
  try {
    const result = await reconcileMaterial(keys, report.value.scope)
    report.value.rows = report.value.rows.map(row => result.rows.find(item => item.key === row.key) ?? row)
  } catch (e) { report.value = undefined; throw e }
  finally { busy.value = false }
}
</script>
