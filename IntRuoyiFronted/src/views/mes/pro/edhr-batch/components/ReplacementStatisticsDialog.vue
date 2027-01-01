<template>
  <el-dialog
    v-model="visible"
    title="物料映射统计"
    width="min(1160px, 96vw)"
    top="5vh"
    append-to-body
    @closed="emit('closed')"
  >
    <div class="statistics" data-material-statistics>
      <div class="fields">
        <label
          >起点来源
          <el-select v-model="mode" aria-label="起点来源">
            <el-option label="取自订单节点" value="order" />
            <el-option label="手动指定时间" value="manual" />
          </el-select>
        </label>
        <template v-if="mode === 'order'">
          <label
            >参考订单
            <el-select
              v-model="orderId"
              aria-label="参考订单"
              filterable
              clearable
              :loading="loadingOrders"
              placeholder="输入或选择工单号"
            >
              <el-option v-for="o in orders" :key="o.id" :value="o.id" :label="o.code">
                {{ o.code }} <span class="joined">加入于 {{ o.joined }}</span>
              </el-option>
            </el-select>
          </label>
          <label
            >选择节点
            <el-select v-model="node" aria-label="选择节点">
              <el-option
                v-for="item in nodes"
                :key="item.key"
                :label="item.label"
                :value="item.key"
              />
            </el-select>
          </label>
        </template>
        <label v-else class="wide"
          >开始时间
          <el-date-picker
            v-model="manual"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            placeholder="选择日期和时间"
            aria-label="开始时间"
          />
        </label>
        <label class="wide"
          >统计依据
          <el-select v-model="basis" aria-label="统计依据">
            <el-option
              v-for="item in nodes"
              :key="item.key"
              :label="'按' + item.label + '时间'"
              :value="item.key"
            />
            <el-option label="按领补料单据日期" value="BILL" />
          </el-select>
        </label>
      </div>
      <el-alert
        v-if="mode === 'order' && ordersError"
        type="error"
        :closable="false"
        :title="ordersError"
      />
      <aside v-else aria-live="polite">
        <template v-if="start">
          <b>{{ start }} 起</b>
          <span v-if="mode === 'order'"
            >取自 {{ reference?.code }} 的{{ selectedNode.label }}。</span
          >
          <span v-else>手动选择。</span>
          {{
            basis === 'BILL'
              ? '逐张判断领料单和补料单的日期。'
              : '按' + basisLabel + '时间筛选，计入整张工单的领料和补料。'
          }}
        </template>
        <template v-else-if="mode === 'manual'">请选择开始时间。</template>
        <template v-else-if="reference"
          >{{ reference.code }} 暂无{{ selectedNode.label }}时间，请选择其他节点或订单。</template
        >
        <template v-else>请选择参考订单。</template>
      </aside>
      <p class="note"
        ><span v-if="mode === 'order'">参考订单只用来取时间。</span
        >统计范围包含起点，截止到查询时刻，时间均为北京时间。</p
      >

      <section v-if="start" v-loading="loading" aria-live="polite">
        <header>
          <h3>对应物料汇总</h3>
          <span v-if="result">{{ result.orders }} 张工单　·　{{ result.sources }} 条来源明细</span>
        </header>
        <el-alert v-if="queryError" type="error" :closable="false" :title="queryError" />
        <template v-else-if="result?.rows.length">
          <div class="scroll">
            <table>
              <thead>
                <tr>
                  <th>工序</th><th>工艺物料</th><th>实际物料</th> <th class="num">工单数</th
                  ><th class="num">映射批号数</th> <th>单位</th><th class="num">领料</th
                  ><th class="num">补料</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="(row, i) in result.rows" :key="i">
                  <td>{{ row.process }}</td>
                  <td
                    ><b>{{ row.inputName }}</b
                    ><small>{{ row.input }}</small></td
                  >
                  <td
                    >{{ row.actualName }}<small>{{ row.actual }}</small></td
                  >
                  <td class="num">{{ row.orderCount }}</td>
                  <td class="num">{{ row.lotCount }}</td>
                  <td>{{ row.unit || '—' }}</td>
                  <td class="num"
                    ><strong>{{ amount(row.picked) }}</strong></td
                  >
                  <td class="num">{{ amount(row.supplied) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <p class="note">纳入工单　{{ included }}</p>
          <p v-if="hasPreview" class="note">未完工工单的映射批号为预览，正式批号以完工记录为准。</p>
          <p v-if="hasShared" class="note"
            >同一分录被多组物料引用时，各组分别显示，来源明细只计一次。请勿跨组累加共用分录。</p
          >
          <details>
            <summary>查看原始单据、批号与映射批号</summary>
            <div class="scroll">
              <table>
                <thead>
                  <tr>
                    <th>生产订单</th><th>工序与工艺物料</th><th>实际物料</th><th>单号与日期</th>
                    <th>原批号</th><th>映射批号</th><th class="num">数量</th>
                  </tr>
                </thead>
                <tbody v-for="(row, i) in result.rows" :key="i">
                  <tr v-for="(line, j) in row.lines" :key="j">
                    <td>{{ line.orderCode }}<small v-if="line.shared">共用分录</small></td>
                    <td
                      >{{ row.process }} · {{ row.inputName }}<small>{{ row.input }}</small></td
                    >
                    <td
                      >{{ row.actualName }}<small>{{ row.actual }}</small></td
                    >
                    <td
                      >{{ line.bill }}<small>{{ line.date || '—' }}</small></td
                    >
                    <td class="lot">{{ line.lot || '—' }}</td>
                    <td class="lot"
                      >{{ line.number || '—' }}<small v-if="line.preview">预览</small></td
                    >
                    <td class="num"
                      >{{ line.supplement ? '补料' : '领料' }} {{ amount(line.quantity) }}
                      {{ row.unit }}</td
                    >
                  </tr>
                </tbody>
              </table>
            </div>
          </details>
        </template>
        <p v-else-if="result" class="empty">没有符合此条件的记录。</p>
      </section>
    </div>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, shallowRef, watch } from 'vue'
import {
  getMaterialStatistics,
  getReferenceOrders,
  type OrderNode,
  type ReferenceOrder,
  type StatisticsBasis,
  type StatisticsResult
} from '@/api/mes/pro/edhr/replacementStatistics'

const emit = defineEmits<{ (event: 'closed'): void }>()
const visible = ref(true)
const nodes = [
  { key: 'JOINED', field: 'joined', label: '加入活跃订单' },
  { key: 'COMPLETED', field: 'completed', label: '生产完工' },
  { key: 'PRODUCTION', field: 'production', label: '生产放行' },
  { key: 'MARKET', field: 'market', label: '上市放行' }
] as const
const mode = ref<'order' | 'manual'>('order')
const manual = ref('')
const orderId = ref('')
const node = ref<OrderNode>('PRODUCTION')
const basis = ref<StatisticsBasis>('MARKET')
const orders = shallowRef<ReferenceOrder[]>([])
const loadingOrders = ref(false)
const ordersError = ref('')
const loading = ref(false)
const queryError = ref('')
const result = shallowRef<StatisticsResult>()
const reference = computed(() => orders.value.find((o) => o.id === orderId.value))
const selectedNode = computed(() => nodes.find((n) => n.key === node.value)!)
const basisLabel = computed(() => nodes.find((n) => n.key === basis.value)?.label)
const start = computed(() =>
  mode.value === 'manual' ? manual.value : reference.value?.[selectedNode.value.field]
)
const lines = computed(() => result.value?.rows.flatMap((row) => row.lines) ?? [])
const included = computed(() =>
  [...new Set(lines.value.map((line) => line.orderCode + '（' + line.includedAt + '）'))].join('、')
)
const hasShared = computed(() => lines.value.some((line) => line.shared))
const hasPreview = computed(() => lines.value.some((line) => line.preview))

function amount(value?: string) {
  if (value == null) return '—'
  const [whole, decimals] = value.split('.')
  return whole.replace(/\B(?=(\d{3})+(?!\d))/g, ',') + (decimals ? '.' + decimals : '')
}

onMounted(async () => {
  loadingOrders.value = true
  try {
    orders.value = await getReferenceOrders()
  } catch (e) {
    ordersError.value = e instanceof Error ? e.message : String(e)
  } finally {
    loadingOrders.value = false
  }
})

watch([start, basis], async ([time, by], _, onCleanup) => {
  let current = true
  onCleanup(() => {
    current = false
  })
  result.value = undefined
  queryError.value = ''
  loading.value = !!time
  if (!time) return
  try {
    const data = await getMaterialStatistics(time, by)
    if (current) result.value = data
  } catch (e) {
    if (current) queryError.value = e instanceof Error ? e.message : String(e)
  } finally {
    if (current) loading.value = false
  }
})
</script>

<style scoped>
.statistics {
  max-height: 76vh;
  padding: 2px 8px 8px;
  overflow: auto;
  font-variant-numeric: tabular-nums;
}
.fields,
header {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
  justify-content: space-between;
}
label {
  display: grid;
  flex: 1 1 172px;
  gap: 6px;
  min-width: 0;
}
.wide {
  flex: 1.2 1 220px;
}
.fields :deep(.el-date-editor) {
  width: 100%;
}
aside {
  padding: 12px 14px;
  margin-top: 18px;
  line-height: 1.7;
  color: #164c49;
  background: #eef7f5;
  border-left: 3px solid #128375;
}
aside b {
  margin-right: 16px;
}
.note,
small,
.joined {
  color: var(--el-text-color-secondary);
  font-size: 13px;
  line-height: 1.7;
}
.note {
  margin: 10px 0 0;
}
small {
  display: block;
}
.joined {
  margin-left: 12px;
}
section,
details {
  padding-top: 16px;
  margin-top: 18px;
  border-top: 1px solid var(--el-border-color-light);
}
header,
summary,
strong {
  color: #006b59;
}
h3 {
  margin: 0;
  font-size: 17px;
  color: var(--el-text-color-primary);
}
summary {
  font-weight: 600;
  cursor: pointer;
}
.scroll {
  margin-top: 12px;
  overflow: auto;
}
table {
  width: 100%;
  text-align: left;
  white-space: nowrap;
  border-collapse: collapse;
}
th,
td {
  padding: 10px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
th {
  font-weight: 500;
  background: var(--el-fill-color-light);
}
.num {
  text-align: right;
}
.lot {
  min-width: 115px;
  max-width: 210px;
  overflow-wrap: anywhere;
  white-space: normal;
}
.empty {
  padding: 20px;
  text-align: center;
}
.el-alert {
  margin-top: 12px;
}
</style>
