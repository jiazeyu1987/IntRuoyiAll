<template>
  <el-button v-if="enabled" class="app-test-button" @click="open">{{ title }}</el-button>
  <Dialog
    v-model="visible"
    :title="title"
    width="780px"
    :close-on-click-modal="false"
    :close-on-press-escape="!busy"
    :before-close="beforeClose"
    @closed="clear"
  >
    <el-alert
      type="warning"
      :closable="false"
      show-icon
      title="仅限测试A演练。必检异常仍保留，签名不改变正式订单状态，不产生上市许可。"
    />
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <template v-if="selected">
      <h3>{{ selected.workOrderCode }} · 批次 {{ selected.batchCode }}</h3>
      <p v-if="selected.productionSignatureId"
        >生产演练签名：{{ selected.productionSignatureId }}</p
      >
      <el-collapse v-if="selected.exceptions.length">
        <el-collapse-item :title="`完工异常（${selected.exceptions.length} 项）`">
          <ol class="max-h-200px overflow-auto">
            <li v-for="(issue, i) in selected.exceptions" :key="i">{{ issue.message }}</li>
          </ol>
        </el-collapse-item>
      </el-collapse>
      <SignatureCredentialInput v-model="credential" class="my-16px" :disabled="busy" />
    </template>
    <el-table v-else v-loading="busy" :data="rows" empty-text="暂无可查看的演练申请">
      <el-table-column prop="workOrderCode" label="订单号" />
      <el-table-column prop="batchCode" label="批次" min-width="145" />
      <el-table-column label="演练状态" min-width="135">
        <template #default="{ row }">
          {{
            row.marketSignatureId
              ? '上市演练完成'
              : row.productionSignatureId
                ? '待上市演练'
                : '待生产演练'
          }}
        </template>
      </el-table-column>
      <el-table-column label="操作" width="125">
        <template #default="{ row }">
          <span v-if="signature(row)">已签名 #{{ signature(row) }}</span>
          <el-button v-else link type="primary" @click="selected = row">核对并签名</el-button>
        </template>
      </el-table-column>
    </el-table>
    <template #footer>
      <el-button :disabled="busy" @click="selected ? clear() : (visible = false)">{{
        selected ? '返回' : '关闭'
      }}</el-button>
      <el-button
        v-if="selected"
        type="primary"
        :loading="busy"
        :disabled="!credential"
        @click="submit"
      >
        确认{{ title }}
      </el-button>
      <el-button v-else :loading="busy" @click="open">刷新演练记录</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import { useTestMode } from '@/store/modules/testMode'
import { checkPermi } from '@/utils/permission'
import { authContextRevision, getVisitTenantId } from '@/utils/auth'
import SignatureCredentialInput from '@/components/SignatureCredentialInput/SignatureCredentialInput.vue'
import {
  getRehearsals,
  rehearsalEnabled,
  signRehearsal,
  type RehearsalItem,
  type RehearsalStage
} from '@/api/mes/pro/productionRelease/rehearsal'

const props = defineProps<{ stage: RehearsalStage }>()
const production = props.stage === 'pqc'
const title = production ? '生产放行演练' : '上市放行演练'
const signature = (row: RehearsalItem) =>
  production ? row.productionSignatureId : row.marketSignatureId
const enabled = ref(false)
const visible = ref(false)
const busy = ref(false)
const credential = ref('')
const error = ref('')
const rows = ref<RehearsalItem[]>([])
const selected = ref<RehearsalItem>()
const message = useMessage()
const clear = () => {
  credential.value = ''
  selected.value = undefined
  error.value = ''
}
const beforeClose = (done: () => void) => {
  if (!busy.value) done()
}
watch(
  [useTestMode(), authContextRevision],
  async ([testing], _, onCleanup) => {
    let active = true
    onCleanup(() => {
      active = false
    })
    enabled.value = false
    visible.value = false
    rows.value = []
    clear()
    if (
      !testing ||
      getVisitTenantId() ||
      !checkPermi([
        production ? 'mes:pro-production-release:pqc-approve' : 'mes:pro-edhr-release:approve'
      ])
    )
      return
    try {
      const allowed = await rehearsalEnabled()
      if (active) enabled.value = allowed === true
    } catch (e) {
      if (active) message.error(e instanceof Error ? e.message : '无法核对放行演练开关。')
    }
  },
  { immediate: true }
)

const open = async () => {
  if (busy.value) return
  visible.value = true
  busy.value = true
  clear()
  rows.value = []
  const revision = authContextRevision.value
  try {
    const list = await getRehearsals(props.stage)
    if (revision === authContextRevision.value) rows.value = list
  } catch (e) {
    error.value = e instanceof Error ? e.message : '无法读取演练申请。'
  } finally {
    busy.value = false
  }
}
const submit = async () => {
  const item = selected.value
  if (!item || busy.value || !credential.value) return
  busy.value = true
  try {
    const receipt = await signRehearsal(props.stage, item, credential.value)
    if (selected.value !== item) return
    if (
      String(receipt.applicationId) !== String(item.applicationId) ||
      receipt.version !== item.version ||
      !signature(receipt)
    ) {
      throw new Error('未收到匹配的演练签名回执。')
    }
    rows.value = rows.value.map((row) => (row === item ? receipt : row))
    clear()
    message.success(`${title}已签名，正式放行状态不变。`)
  } catch (e) {
    clear()
    rows.value = []
    error.value = `${e instanceof Error ? e.message : '未确认演练签名。'} 请刷新演练记录后核对。`
  } finally {
    busy.value = false
  }
}
</script>
