<template>
  <el-dialog
    v-model="visible"
    title="复制租户"
    width="710px"
    :close-on-click-modal="false"
    :close-on-press-escape="!busy"
    :show-close="!busy"
  >
    <el-form label-width="110px" :disabled="busy || !!result">
      <el-form-item label="来源租户"
        ><strong>{{ source?.name }}</strong
        ><span class="ml-12px">编号 {{ source?.id }}</span></el-form-item
      >
      <el-form-item label="沿用套餐">
        <span v-if="packageName"
          >{{ packageName }} · {{ source?.accountCount }} 个账号额度 · 沿用原到期时间</span
        >
        <span v-else class="text-red-500">未找到来源套餐，请先核对套餐状态和查看权限。</span>
      </el-form-item>
      <el-form-item required label="新租户名称"
        ><el-input
          v-model.trim="name"
          placeholder="请输入未使用的租户名称"
          maxlength="30"
          show-word-limit
      /></el-form-item>
      <el-form-item label="复制范围">
        <el-checkbox-group v-model="scopes" class="copy-scopes">
          <el-checkbox value="ACCOUNTS" disabled>部门、岗位、用户、业务权限及签名授权</el-checkbox>
          <el-checkbox value="APPROVAL_POLICIES">业务审批策略及关联审批流程</el-checkbox>
          <el-checkbox value="ERP">ERP 业务账、金蝶订单及用料</el-checkbox>
          <el-checkbox value="PRODUCTS" :disabled="certificates">产品目录、项目与关联</el-checkbox>
          <el-checkbox value="DEVICES">车间、工位、设备与分组</el-checkbox>
          <el-checkbox value="DOCUMENT_RULES" :disabled="certificates"
            >文控目录、审批路线和有效签名图片</el-checkbox
          >
          <el-checkbox value="CERTIFICATES" @change="syncDependencies"
            >有效注册证、当前版本和正式附件</el-checkbox
          >
          <el-checkbox value="SHOWROOM">展厅内容、布局与附件</el-checkbox>
          <el-checkbox value="EDHR">工艺路线、批记录配置与检验规程</el-checkbox>
        </el-checkbox-group>
      </el-form-item>
      <template v-if="edhr">
        <el-form-item label="工艺范围">
          <el-radio-group v-model="allActiveRoutes">
            <el-radio :value="true">全部启用路线</el-radio>
            <el-radio :value="false">指定一条路线</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="!allActiveRoutes" label="生产订单号"
          ><el-input
            v-model.trim="orderCode"
            placeholder="可选，填写后校验未投产订单与路线是否匹配"
            maxlength="64"
        /></el-form-item>
        <el-form-item v-if="!allActiveRoutes" required label="工艺路线编码"
          ><el-input v-model.trim="routeCode" placeholder="对应产品的正式路线" maxlength="100"
        /></el-form-item>
      </template>
    </el-form>
    <el-alert
      v-if="result?.tenantId"
      type="success"
      :closable="false"
      :title="`已创建 ${result.name}（编号 ${result.tenantId}）。请选择新租户并用原账号登录。`"
    />
    <template v-else>
      <el-alert
        type="warning"
        :closable="false"
        title="原账号、密码、PIN 和锁定状态一并保留。管理员由新租户独立初始化，受保护的管理角色不复制。"
      />
      <div class="copy-note">
        <p
          >只新建租户，不覆盖已有数据。副本关闭 ERP
          外部写入，不复制生产历史、签署记录、放行结果或在途审批。</p
        >
        <p v-if="has('APPROVAL_POLICIES')"
          >复制通用审批策略的当前配置、仍生效的版本及其所需流程。文控受控文件策略随文控复制，工序表单策略随所选工艺路线复制。无法对应的审批人或表单会阻止复制。</p
        >
        <p v-if="has('ERP')"
          >金蝶生产订单按未投产状态复制，包含对应的用料和未关联订单的金蝶用料，不含本地自建订单及其用料。ERP 或展厅所需的产品主数据会一并复制。</p
        >
        <p v-else-if="has('SHOWROOM')">展厅所需的产品主数据会一并复制。</p>
        <p v-if="has('DOCUMENT_RULES')"
          >文控启用系统内置流程，不复制文控正文或自定义文控流程。{{
            certificates ? '注册证提醒默认关闭。' : ''
          }}</p
        >
        <p v-if="has('SHOWROOM')">展厅不会自动对外发布。</p>
        <p v-if="edhr"
          >{{
            allActiveRoutes ? '复制全部启用路线。' : '仅复制指定路线。'
          }}批记录保留源版本状态，未配置的检验规程、人员和权限不会自动补齐。 工序 SOP
          作为独立附件复制。外部文件、动态数据源或无法对应的关联会阻止复制。
          预览通过不代表可以投产或填写。</p
        >
        <p v-else>未选择 eDHR，不复制工艺路线和检验规程。</p>
      </div>
    </template>
    <template v-if="result">
      <p
        ><strong>{{ result.sourceName }} → {{ result.name }}</strong> · 套餐编号
        {{ result.packageId }}</p
      >
      <el-descriptions :column="3" border>
        <el-descriptions-item label="用户">{{ result.users }}</el-descriptions-item>
        <el-descriptions-item label="签名授权">{{ result.signatures }}</el-descriptions-item>
        <el-descriptions-item v-if="has('APPROVAL_POLICIES')" label="通用审批策略">{{
          result.approvalPolicies
        }}</el-descriptions-item>
        <el-descriptions-item v-if="has('APPROVAL_POLICIES')" label="关联审批流程">{{
          result.approvalProcesses
        }}</el-descriptions-item>
        <el-descriptions-item v-if="has('ERP') || edhr" label="生产订单">{{
          result.orders
        }}</el-descriptions-item>
        <el-descriptions-item v-if="has('PRODUCTS') || edhr" label="项目">{{
          result.projects
        }}</el-descriptions-item>
        <el-descriptions-item v-if="has('DEVICES')" label="设备">{{
          result.devices
        }}</el-descriptions-item>
        <el-descriptions-item v-if="has('DOCUMENT_RULES')" label="审批路线">{{
          result.documentRoutes
        }}</el-descriptions-item>
        <el-descriptions-item v-if="certificates" label="注册证">{{
          result.certificates
        }}</el-descriptions-item>
        <el-descriptions-item v-if="has('SHOWROOM')" label="展厅产品">{{
          result.exhibits
        }}</el-descriptions-item>
        <el-descriptions-item label="独立附件">{{ result.files }}</el-descriptions-item>
        <el-descriptions-item v-if="edhr" label="正式路线">{{
          result.routes
        }}</el-descriptions-item>
        <el-descriptions-item v-if="edhr" label="工序">{{ result.steps }}</el-descriptions-item>
        <el-descriptions-item v-if="edhr" label="检验项">{{
          result.inspections
        }}</el-descriptions-item>
        <el-descriptions-item v-if="edhr" label="工艺方案">{{
          result.crafts
        }}</el-descriptions-item>
        <el-descriptions-item v-if="edhr" label="批记录绑定（含草稿）">{{
          result.records
        }}</el-descriptions-item>
        <el-descriptions-item v-if="edhr" label="表单槽位">{{ result.slots }}</el-descriptions-item>
        <el-descriptions-item v-if="edhr" label="路线 BOM 明细">{{
          result.productBoms
        }}</el-descriptions-item>
        <el-descriptions-item v-if="edhr" label="工序 SOP 附件">{{
          result.sopFiles
        }}</el-descriptions-item>
        <el-descriptions-item v-if="edhr" label="工序表单权限规则">{{
          result.formRules
        }}</el-descriptions-item>
        <el-descriptions-item v-if="edhr" label="任务分配与时限规则">{{
          result.taskRules
        }}</el-descriptions-item>
        <el-descriptions-item v-if="edhr" label="单元格联动规则">{{
          result.cellLinks
        }}</el-descriptions-item>
        <el-descriptions-item v-if="edhr" label="重复行组">{{
          result.repeatGroups
        }}</el-descriptions-item>
      </el-descriptions>
      <el-alert
        v-if="edhr && result.records === 0"
        type="warning"
        :closable="false"
        title="所选路线没有批记录绑定，复制后仍需配置才能填写。"
      />
      <p v-if="!result.tenantId" class="copy-note"
        >请核对复制方向与数量，预览 15 分钟内有效。确认后将创建新租户，大批量复制请勿重复提交。</p
      >
    </template>
    <template #footer>
      <el-button :disabled="busy" @click="visible = false">关闭</el-button>
      <template v-if="!result?.tenantId">
        <el-button v-if="result" :disabled="busy" @click="result = undefined">修改</el-button>
        <el-button type="primary" :loading="busy" :disabled="!ready" @click="submit">{{
          result ? '确认复制' : '检查并预览'
        }}</el-button>
      </template>
    </template>
  </el-dialog>
</template>
<script setup lang="ts">
import request from '@/config/axios'
import type { TenantVO } from '@/api/system/tenant'
import type { TenantPackageVO } from '@/api/system/tenantPackage'

type Source = Pick<TenantVO, 'id' | 'name' | 'packageId' | 'accountCount'>
interface Result {
  sourceName: string
  name: string
  packageId: number
  users: number
  signatures: number
  approvalPolicies: number
  approvalProcesses: number
  orders: number
  projects: number
  devices: number
  documentRoutes: number
  certificates: number
  exhibits: number
  files: number
  routes: number
  steps: number
  inspections: number
  records: number
  slots: number
  crafts: number
  productBoms: number
  sopFiles: number
  formRules: number
  taskRules: number
  cellLinks: number
  repeatGroups: number
  previewId?: string
  tenantId?: number
}
const props = defineProps<{ packages: TenantPackageVO[] }>()
const emit = defineEmits<{ success: [] }>()
const visible = ref(false)
const busy = ref(false)
const source = ref<Source>()
const name = ref('')
const allActiveRoutes = ref(true)
const orderCode = ref('')
const routeCode = ref('')
const result = ref<Result>()
const scopes = ref<string[]>([])
const has = (key: string) => scopes.value.includes(key)
const edhr = computed(() => has('EDHR'))
const certificates = computed(() => has('CERTIFICATES'))
const packageName = computed(
  () => props.packages.find((p) => p.id === source.value?.packageId)?.name
)
const syncDependencies = () => {
  if (certificates.value)
    scopes.value = [...new Set([...scopes.value, 'PRODUCTS', 'DOCUMENT_RULES'])]
}
const ready = computed(
  () =>
    !!source.value &&
    !!packageName.value &&
    !!name.value &&
    name.value !== source.value.name &&
    (!edhr.value || allActiveRoutes.value || !!routeCode.value)
)
const open = (row: Source) => {
  if (busy.value) return
  source.value = {
    id: row.id,
    name: row.name,
    packageId: row.packageId,
    accountCount: row.accountCount
  }
  name.value = ''
  allActiveRoutes.value = true
  orderCode.value = ''
  routeCode.value = ''
  result.value = undefined
  scopes.value = [
    'ACCOUNTS',
    'ERP',
    'PRODUCTS',
    'DEVICES',
    'DOCUMENT_RULES',
    'CERTIFICATES',
    'SHOWROOM'
  ]
  visible.value = true
}
const submit = async () => {
  if (!source.value || !ready.value || busy.value || result.value?.tenantId) return
  busy.value = true
  const previewId = result.value?.previewId
  try {
    const response = await request.post<Result>({
      url: `/erp/tenant-copy/business/${previewId ? 'execute' : 'preview'}`,
      data: {
        source: source.value.id,
        name: name.value,
        scopes: scopes.value,
        previewId,
        allActiveRoutes: edhr.value && allActiveRoutes.value,
        ...(edhr.value && !allActiveRoutes.value
          ? { orderCode: orderCode.value || undefined, routeCode: routeCode.value }
          : {})
      },
      timeout: 7260000
    })
    if (previewId ? !response.tenantId : !response.previewId)
      throw new Error('复制结果缺少租户编号或预览凭据')
    result.value = response
    if (response.tenantId) emit('success')
  } catch (error) {
    result.value = undefined
    throw error
  } finally {
    busy.value = false
  }
}
defineExpose({ open })
</script>
<style scoped>
.copy-scopes {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  width: 100%;
}
.copy-scopes > :first-child {
  grid-column: 1/-1;
}
.copy-note {
  font-size: 13px;
  line-height: 1.6;
  color: var(--el-text-color-secondary);
}
</style>
