<template>
  <el-button v-hasPermi="[editPermissions[resource]]" link type="primary" @click.stop="open">
    修改记录
  </el-button>
  <Teleport v-if="visible" to="body">
    <Dialog v-model="visible" title="修改记录" width="min(860px, 94vw)">
      <div class="mb-12px text-13px text-gray-500">
        当前记录 {{ label ?? recordId }} · 仅显示此功能启用后的手工修改
      </div>
      <div v-loading="loading" class="min-h-96px">
        <el-empty v-if="!loading && !entries.length" description="暂无修改记录" :image-size="64" />
        <el-scrollbar v-else :key="pageNo" max-height="55vh">
          <section v-for="entry in entries" :key="entry.id" class="mb-16px">
            <div class="mb-8px flex flex-wrap items-center gap-12px">
              <strong>{{ formatDateTimeValue(entry.createTime) }}</strong>
              <span>操作人 {{ entry.operatorName }}（用户编号 {{ entry.operatorId }}）</span>
            </div>
            <table class="changes">
              <thead>
                <tr><th>字段</th><th>修改前</th><th>修改后</th></tr>
              </thead>
              <tbody>
                <tr v-for="change in entry.changes" :key="change.detailId + '-' + change.field">
                  <td>
                    {{ fieldNames[change.field] }}
                    <div v-if="change.detailId" class="text-12px text-gray-500">
                      明细编号 {{ change.detailId }}
                    </div>
                  </td>
                  <td>{{ displayValue(change.field, change.before) }}</td>
                  <td>{{ displayValue(change.field, change.after) }}</td>
                </tr>
              </tbody>
            </table>
          </section>
        </el-scrollbar>
      </div>
      <template #footer>
        <div class="flex flex-wrap items-center justify-end gap-12px">
          <el-pagination
            v-if="total > pageSize"
            :current-page="pageNo"
            :page-size="pageSize"
            :total="total"
            :disabled="loading"
            layout="total, prev, pager, next"
            @current-change="loadPage"
          />
          <el-button @click="visible = false">关闭</el-button>
        </div>
      </template>
    </Dialog>
  </Teleport>
</template>

<script setup lang="ts">
import { businessRecordRemark } from '@/utils/errorMessage'
import {
  editPermissions,
  getEditHistoryPage,
  type EditHistoryEntry,
  type EditResource
} from '@/api/erp/edit-history'
import { formatDateTimeValue } from '@/utils/formatTime'

const props = defineProps<{ resource: EditResource; recordId: string | number; label?: string }>()
const visible = ref(false)
const loading = ref(false)
const entries = ref<EditHistoryEntry[]>([])
const pageNo = ref(1)
const pageSize = 5
const total = ref(0)
let requestId = 0

watch([() => props.resource, () => props.recordId], () => {
  visible.value = false
})
watch(visible, (show) => {
  if (!show) {
    requestId++
    entries.value = []
    total.value = 0
  }
})

const loadPage = async (page: number) => {
  const current = ++requestId
  loading.value = true
  try {
    const data = await getEditHistoryPage({
      resource: props.resource,
      recordId: props.recordId,
      pageNo: page,
      pageSize
    })
    if (current !== requestId) return
    entries.value = data.list
    total.value = data.total
    pageNo.value = page
  } catch (error) {
    if (current === requestId) visible.value = false
    throw error
  } finally {
    if (current === requestId) loading.value = false
  }
}

const open = async () => {
  visible.value = true
  await loadPage(1)
}

const displayValue = (field: string, value?: string | null) => {
  if (value == null) return '（未填写）'
  if (value === '') return '（空字符串）'
  if (field === 'status' && value === '0') return '开启'
  if (field === 'status' && value === '1') return '关闭'
  return field === 'remark' ? businessRecordRemark(value) : value
}

const fieldNames: Record<string, string> = {
  name: '名称',
  barCode: '条码',
  categoryId: '分类编号',
  unitId: '单位编号',
  status: '状态',
  standard: '规格',
  remark: '备注',
  expiryDay: '保质期（天）',
  weight: '重量',
  purchasePrice: '采购价格',
  salePrice: '销售价格',
  minPrice: '最低价格',
  count: '库存量',
  childMaterialCode: '子项物料编码',
  childMaterialName: '子项物料名称',
  childMaterialSpecification: '子项规格',
  childUnitName: '子项单位',
  numerator: '分子',
  denominator: '分母',
  requiredQuantity: '应发数量',
  demandTime: '需求日期',
  drawingNumber: '图号',
  billDate: '单据日期',
  stockOrgName: '库存组织名称',
  productionOrgName: '生产组织名称',
  departmentName: '部门',
  description: '备注',
  materialNumber: '物料编码',
  materialName: '物料名称',
  materialSpecification: '物料规格',
  unitName: '单位',
  requestedQuantity: '申请数量',
  actualQuantity: '实发数量',
  warehouseName: '仓库名称',
  stockLocationName: '仓位',
  lotNumber: '批号',
  productionOrderNo: '生产订单号',
  workshopName: '车间',
  stockStatusName: '库存状态',
  quantity: '库存数量',
  stockOrgNumber: '库存组织编码',
  warehouseNumber: '仓库编码',
  requestDate: '需求日期'
}
</script>

<style scoped>
.changes {
  width: 100%;
  table-layout: fixed;
  border-collapse: collapse;
}
.changes th,
.changes td {
  padding: 8px 12px;
  text-align: left;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  border: 1px solid var(--el-border-color-lighter);
}
.changes th {
  background: var(--el-fill-color-light);
}
.changes th:first-child {
  width: 25%;
}
</style>
