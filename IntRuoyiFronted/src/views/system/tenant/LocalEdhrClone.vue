<template>
  <el-dialog
    v-model="visible"
    title="新建本地 eDHR 放行副本"
    width="580px"
    :close-on-click-modal="false"
    :show-close="!busy"
    :close-on-press-escape="!busy"
  >
    <el-alert
      type="warning"
      :closable="false"
      title="仅限本机演练。副本沿用测试1的套餐、原密码和本人签名验证方式。停用、锁定、待改密的账号仍保留原状态。"
    />
    <p
      >复制一张未投产的金蝶订单、用料、领补料、对应正式路线和检验规程。仅支持无正式表单绑定、无设备组和
      SOP 的独立路线。不复制生产结果、签名图片、历史签名、待办或放行记录。副本关闭 ERP 外部写入。</p
    >
    <el-form label-width="110px" :disabled="busy || !!result">
      <el-form-item label="目标租户">
        <el-input
          v-model.trim="suffix"
          maxlength="18"
          placeholder="3 至 18 位字母、数字、短横线或下划线"
          ><template #prepend>测试1-eDHR-</template></el-input
        >
      </el-form-item>
      <el-form-item label="生产订单号"
        ><el-input v-model.trim="orderCode" maxlength="64"
      /></el-form-item>
      <el-form-item label="工艺路线编码"
        ><el-input v-model.trim="routeCode" maxlength="100"
      /></el-form-item>
    </el-form>
    <el-alert
      v-if="result?.tenantId"
      type="success"
      :closable="false"
      :title="`已创建 ${result.name}，请重新登录副本，从生产组长加入订单开始。`"
    />
    <el-descriptions v-if="result" :column="2" border class="mt-12px">
      <el-descriptions-item label="用户">{{ result.users }}</el-descriptions-item>
      <el-descriptions-item label="工序">{{ result.steps }}</el-descriptions-item>
      <el-descriptions-item label="检验项">{{ result.inspections }}</el-descriptions-item>
      <el-descriptions-item label="领料明细">{{ result.picks }}</el-descriptions-item>
    </el-descriptions>
    <template #footer>
      <el-button :disabled="busy" @click="visible = false">关闭</el-button>
      <template v-if="!result?.tenantId">
        <el-button v-if="result" :disabled="busy" @click="result = undefined">修改</el-button>
        <el-button type="primary" :disabled="!ready" :loading="busy" @click="submit">{{
          result ? '确认创建副本' : '检查并预览'
        }}</el-button>
      </template>
    </template>
  </el-dialog>
</template>
<script setup lang="ts">
import request from '@/config/axios'
interface Result {
  name: string
  users: number
  steps: number
  inspections: number
  picks: number
  previewId?: string
  tenantId?: number
}
const emit = defineEmits<{ success: [] }>()
const source = ref<number>()
const suffix = ref('')
const orderCode = ref('')
const routeCode = ref('')
const visible = ref(false)
const busy = ref(false)
const result = ref<Result>()
const ready = computed(
  () => /^[a-zA-Z0-9_-]{3,18}$/.test(suffix.value) && !!orderCode.value && !!routeCode.value
)
const open = (id: number) => {
  source.value = id
  result.value = undefined
  suffix.value = ''
  orderCode.value = ''
  routeCode.value = ''
  visible.value = true
}
const submit = async () => {
  if (busy.value || !ready.value || result.value?.tenantId) return
  busy.value = true
  const previewId = result.value?.previewId
  try {
    result.value = await request.post<Result>({
      url: `/mes/pro/local-edhr-clone/${previewId ? 'execute' : 'preview'}`,
      data: {
        source: source.value,
        name: `测试1-eDHR-${suffix.value}`,
        orderCode: orderCode.value,
        routeCode: routeCode.value,
        previewId
      },
      timeout: 660000
    })
    if (result.value.tenantId) emit('success')
  } catch (error) {
    result.value = undefined
    throw error
  } finally {
    busy.value = false
  }
}
defineExpose({ open })
</script>
